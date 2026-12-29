import { chromium } from "playwright";
import { randomUUID, createHash } from "node:crypto";

const base = process.env.CHECK_BASE_URL || "http://127.0.0.1:8888";
const browser = await chromium.launch({ headless: true });
const page = await browser.newPage();
const slug = `mcp-check-${Date.now()}`;
let adminToken;
let keyInfo;
let secret;
let articleCreated = false;
let mediaId;
let chunkMediaId;
let uploadId;

async function admin(path, method = "GET", data) {
  const response = await page.request.fetch(`${base}${path}`, { method, headers: { Authorization: `Bearer ${adminToken}` }, data });
  const body = await response.json();
  if (!response.ok() || body.code !== 0) throw new Error(`${path}: ${body.message || response.status()}`);
  return body.data;
}

async function rpc(method, params, id = 1) {
  const response = await page.request.post(`${base}/mcp/website`, {
    headers: { Authorization: `Bearer ${secret}`, "MCP-Protocol-Version": "2025-03-26", Accept: "application/json, text/event-stream" },
    data: { jsonrpc: "2.0", id, method, params },
  });
  const body = await response.json();
  if (!response.ok() || body.error || body.result?.isError) throw new Error(`${method}: ${JSON.stringify(body)}`);
  return body.result;
}

try {
  await page.goto(`${base}/admin/`, { waitUntil: "networkidle" });
  await page.getByRole("button", { name: "验证并进入" }).click();
  await page.locator(".admin-shell").waitFor();
  adminToken = await page.evaluate(() => localStorage.getItem("websiteAdminToken"));
  await page.getByRole("button", { name: "API Key" }).click();
  await page.getByRole("heading", { name: "MCP 接入" }).waitFor();
  if (!(await page.locator(".automation-agent-docs code").first().textContent())?.endsWith("/mcp/website")) throw new Error("Admin MCP URL is missing");
  const created = await admin("/admin/api/website/automation-keys", "POST", {
    name: `MCP check ${slug}`,
    permissions: ["articles.read", "articles.create", "articles.update", "articles.delete", "articles.publish", "media.read", "media.upload", "media.delete", "audit.read"],
  });
  secret = created.key;
  keyInfo = created.keyInfo;

  const init = await rpc("initialize", { protocolVersion: "2025-03-26", capabilities: {}, clientInfo: { name: "check", version: "1" } });
  if (init.protocolVersion !== "2025-03-26") throw new Error("Protocol negotiation failed");
  const unauthenticated = await page.request.post(`${base}/mcp/website`, {
    data: { jsonrpc: "2.0", id: 2, method: "tools/list", params: {} },
  });
  if (unauthenticated.status() !== 401) throw new Error(`Unauthenticated MCP request returned ${unauthenticated.status()}`);
  const tools = (await rpc("tools/list", {})).tools;
  if (!tools.some(tool => tool.name === "articles_create") || tools.some(tool => tool.name.startsWith("products_"))) throw new Error("Permission-filtered tools/list failed");
  const call = async (name, args) => {
    const write = !name.endsWith("_get") && !name.endsWith("_list") && !name.endsWith("_read") && name !== "media_upload_status" && name !== "media_references";
    if (write) args = { idempotencyKey: randomUUID(), ...args };
    return (await rpc("tools/call", { name, arguments: args })).structuredContent.data;
  };
  const article = await call("articles_create", { slug, category: "验收", title: "MCP 验收", content: "# 原文", contentFormat: "MARKDOWN" });
  articleCreated = true;
  if (article.slug !== slug || article.contentSource !== "# 原文") throw new Error("MCP create failed");
  const found = await call("articles_get", { slug });
  if (found.contentSource !== "# 原文") throw new Error("MCP read failed");
  const updateKey = randomUUID();
  const updated = await call("articles_update", { slug, content: "# 已修改", contentFormat: "MARKDOWN", expectedRevision: found.revision, idempotencyKey: updateKey, runId: slug });
  if (updated.contentSource !== "# 已修改" || updated.title !== "MCP 验收") throw new Error("MCP partial update failed");
  const reconciled = await call("operations_get", { operationKey: updateKey });
  if (reconciled.state !== "SUCCEEDED" || reconciled.result.title !== "MCP 验收") throw new Error("Idempotency reconciliation failed");
  const uploaded = await call("media_upload", { fileName: "check.png", contentType: "image/png", dataBase64: "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/lXcAAAAASUVORK5CYII=" });
  mediaId = uploaded.id;
  if (!uploaded.url?.startsWith("/")) throw new Error("MCP media upload did not return a relative URL");
  if (uploaded.sha256 !== createHash("sha256").update(Buffer.from("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/lXcAAAAASUVORK5CYII=", "base64")).digest("hex")) throw new Error("Upload checksum mismatch");
  const png = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/lXcAAAAASUVORK5CYII=";
  const started = await call("media_upload_start", { fileName: "chunk-check.png", contentType: "image/png", sizeBytes: Buffer.from(png, "base64").length });
  uploadId = started.uploadId;
  const chunk = await call("media_upload_chunk", { uploadId, offset: 0, dataBase64: png });
  if (chunk.offset !== Buffer.from(png, "base64").length) throw new Error("Chunk upload offset incorrect");
  const repeated = await call("media_upload_chunk", { uploadId, offset: 0, dataBase64: png });
  if (repeated.offset !== chunk.offset) throw new Error("Chunk retry changed the upload offset");
  if ((await call("media_upload_status", { uploadId })).offset !== chunk.offset) throw new Error("Upload status is incorrect");
  const chunked = await call("media_upload_finish", { uploadId });
  uploadId = undefined;
  chunkMediaId = chunked.id;
  if (!chunked.url?.startsWith("/")) throw new Error("Chunked upload did not return a relative URL");
  const denied = await rpc("tools/call", { name: "products_list", arguments: {} }).catch(() => "denied");
  if (denied !== "denied") throw new Error("Unauthorized tool call succeeded");
  const oldRoute = await page.request.get(`${base}/automation/website/openapi.json`, { headers: { "X-API-Key": secret } });
  if (oldRoute.status() !== 404) throw new Error(`Legacy API is still exposed: ${oldRoute.status()}`);
  const oldWriteRoute = await page.request.post(`${base}/automation/website/articles`, {
    headers: { "X-API-Key": secret },
    data: { slug: `${slug}-legacy`, category: "验收", title: "旧接口不应可写" },
  });
  if (oldWriteRoute.status() !== 404) throw new Error(`Legacy write API is still exposed: ${oldWriteRoute.status()}`);
  console.log(JSON.stringify({ protocol: init.protocolVersion, tools: tools.map(tool => tool.name), createReadUpdate: true, mediaUpload: true, chunkedUpload: true, reconciliation: true, checksum: true, unauthorizedDenied: true, unauthenticatedDenied: true, oldRoute: 404 }));
} finally {
  const cleanup = async (name, args) => rpc("tools/call", { name, arguments: { idempotencyKey: randomUUID(), ...args } });
  const removeMedia = async id => { const current = (await rpc("tools/call", { name: "media_get", arguments: { id } })).structuredContent.data; await cleanup("media_delete", { id, expectedRevision: current.revision }); };
  if (secret && uploadId) await cleanup("media_upload_cancel", { uploadId }).catch(error => { console.error("Upload cleanup failed", error); process.exitCode = 1; });
  if (secret && chunkMediaId) await removeMedia(chunkMediaId).catch(error => { console.error("Chunk media cleanup failed", error); process.exitCode = 1; });
  if (secret && mediaId) await removeMedia(mediaId).catch(error => { console.error("Media cleanup failed", error); process.exitCode = 1; });
  if (secret && articleCreated) {
    try { const current = (await rpc("tools/call", { name: "articles_get", arguments: { slug } })).structuredContent.data; await cleanup("articles_delete", { slug, expectedRevision: current.revision }); }
    catch(error) { console.error("Article cleanup failed", error); process.exitCode = 1; }
  }
  if (adminToken && keyInfo) {
    await admin(`/admin/api/website/automation-keys/${keyInfo.id}/status`, "PATCH", { enabled: false }).catch(error => { console.error("Key disable failed", error); process.exitCode = 1; });
    await admin(`/admin/api/website/automation-keys/${keyInfo.id}`, "DELETE").catch(error => { console.error("Key cleanup failed", error); process.exitCode = 1; });
  }
  await browser.close();
}

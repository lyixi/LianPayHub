import { chromium } from "playwright";
import { readFile } from "node:fs/promises";
import { randomUUID } from "node:crypto";

const base = process.env.CHECK_BASE_URL || "http://127.0.0.1:8888";
const browser = await chromium.launch({ headless: true });
const page = await browser.newPage({ viewport: { width: 1440, height: 1000 } });
const slug = `icon-check-${Date.now()}`;
let token, product, uploaded, keyInfo, secret;
async function admin(path, method = "GET", data) {
  const response = await page.request.fetch(`${base}${path}`, { method, headers: { Authorization: `Bearer ${token}` }, data });
  const body = await response.json();
  if (!response.ok() || body.code !== 0) throw new Error(`${path}: ${body.message || response.status()}`);
  return body.data;
}
async function tool(name, args) {
  const write = !name.endsWith("_get") && !name.endsWith("_list") && name !== "media_references";
  const response = await page.request.post(`${base}/mcp/website`, {
    headers: { Authorization: `Bearer ${secret}` },
    data: { jsonrpc: "2.0", id: 1, method: "tools/call", params: { name, arguments: write ? { ...args, idempotencyKey: randomUUID() } : args } },
  });
  const body = await response.json();
  if (!response.ok() || body.error || body.result?.isError) throw new Error(`${name}: ${JSON.stringify(body)}`);
  return body.result.structuredContent.data;
}
async function openEditor() {
  await page.goto(`${base}/admin/`, { waitUntil: "networkidle" });
  await page.getByRole("button", { name: "产品管理", exact: true }).click();
  await page.locator(".product-admin-row").filter({ hasText: slug }).getByRole("button", { name: "编辑", exact: true }).click();
  await page.locator(".product-icon-field").waitFor();
}
async function saveEditor() {
  const pending = page.waitForResponse(response => response.url().endsWith(`/admin/api/website/products/${product.id}`) && response.request().method() === "PUT");
  await page.locator(".product-editor-header").getByRole("button", { name: "发布", exact: true }).click();
  const body = await (await pending).json();
  if (body.code !== 0) throw new Error(`Product save: ${body.message}`);
  await page.locator(".product-editor-drawer").waitFor({ state: "hidden" });
  return body.data;
}
try {
  await page.goto(`${base}/admin/`, { waitUntil: "networkidle" });
  await page.getByRole("button", { name: "验证并进入" }).click();
  await page.locator(".admin-shell").waitFor();
  token = await page.evaluate(() => localStorage.getItem("websiteAdminToken"));
  product = await admin("/admin/api/website/products", "POST", { slug, name: "产品图标验收", tagline: "可选图标上传与展示", sortOrder: -999 });
  if (product.iconUrl) throw new Error("Optional icon must start empty");
  await openEditor();
  const uploadPending = page.waitForResponse(response => response.url().endsWith("/admin/api/website/media") && response.request().method() === "POST");
  const buffer = await readFile(new URL("../public/brand/favicon.png", import.meta.url));
  await page.getByLabel("上传产品图标（可选）", { exact: true }).setInputFiles({ name: `${slug}.png`, mimeType: "image/png", buffer });
  const uploadBody = await (await uploadPending).json();
  if (uploadBody.code !== 0) throw new Error("Icon upload failed");
  uploaded = uploadBody.data;
  await page.locator(".product-icon-field .asset-chip img").waitFor();
  await page.locator(".product-icon-field").screenshot({ path: "/tmp/product-icon-admin.png" });
  const saved = await saveEditor();
  if (saved.iconUrl !== uploaded.url || saved.coverUrl) throw new Error("Icon must be saved separately from cover");
  const createdKey = await admin("/admin/api/website/automation-keys", "POST", {
    name: `Icon check ${slug}`, permissions: ["products.read", "products.update", "products.publish", "media.read"],
  });
  keyInfo = createdKey.keyInfo; secret = createdKey.key;
  let current = await tool("products_get", { slug });
  if (current.iconUrl !== uploaded.url) throw new Error("MCP icon read failed");
  if (!(await tool("media_references", { id: uploaded.id })).some(reference => reference.slug === slug)) throw new Error("Icon reference missing");
  for (const width of [1440, 390]) {
    await page.setViewportSize({ width, height: width === 390 ? 844 : 1000 });
    await page.goto(`${base}/product/${slug}`, { waitUntil: "networkidle" });
    await page.locator(".product-hero .product-icon").waitFor();
    const state = await page.locator(".product-hero .product-icon").evaluate(image => ({ loaded: image.complete && image.naturalWidth > 0, url: image.getAttribute("src"), ratio: image.clientWidth / image.clientHeight }));
    if (!state.loaded || state.url !== uploaded.url || state.ratio !== 1) throw new Error("Public icon failed to render correctly");
    if (await page.evaluate(() => document.documentElement.scrollWidth > innerWidth)) throw new Error(`Page overflows at ${width}px`);
    await page.screenshot({ path: `/tmp/product-icon-${width}.png` });
  }
  await page.goto(`${base}/#products`, { waitUntil: "networkidle" });
  await page.locator(`a[href='/product/${slug}'].product-feature .product-icon`).waitFor();
  await page.locator(".products-section").screenshot({ path: "/tmp/product-icon-catalog.png" });
  await page.setViewportSize({ width: 1440, height: 1000 });
  await openEditor();
  await page.locator(".product-icon-field .asset-chip button").click();
  if ((await saveEditor()).iconUrl) throw new Error("Admin icon removal failed");
  current = await tool("products_get", { slug });
  await tool("products_update", { slug, iconUrl: uploaded.url, expectedRevision: current.revision });
  const publicResponse = await page.request.get(`${base}/api/site/v1/products/${slug}`);
  if ((await publicResponse.json()).data.iconUrl !== uploaded.url) throw new Error("MCP icon update not reflected publicly");
  current = await tool("products_get", { slug });
  await tool("products_update", { slug, iconUrl: "", expectedRevision: current.revision });
  await page.goto(`${base}/product/${slug}`, { waitUntil: "networkidle" });
  if (await page.locator(".product-hero .product-icon").count()) throw new Error("Optional icon removal left an empty image");
  console.log(JSON.stringify({ adminUpload: true, adminRemoval: true, mcpReadUpdateClear: true, publicIcon: true, mediaReference: true, responsive: [1440, 390] }));
} finally {
  try {
    if (product) await admin(`/admin/api/website/products/${product.id}`, "DELETE");
    if (uploaded) await admin(`/admin/api/website/media/${uploaded.id}`, "DELETE");
    if (keyInfo) {
      await admin(`/admin/api/website/automation-keys/${keyInfo.id}/status`, "PATCH", { enabled: false });
      await admin(`/admin/api/website/automation-keys/${keyInfo.id}`, "DELETE");
    }
  } finally { await browser.close(); }
}

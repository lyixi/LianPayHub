import assert from "node:assert/strict";
import { chromium } from "playwright";

const base = process.env.CHECK_BASE_URL || "http://127.0.0.1:8888";
const browser = await chromium.launch({ executablePath: process.env.CHROME_BIN });
try {
  const page = await browser.newPage({ viewport: { width: 1280, height: 850 } });
  const errors = [];
  page.on("pageerror", error => errors.push(error.message));
  let permissions = ["products", "articles", "media", "pages", "leads", "content", "site", "redirects", "automation"]
    .map(name => name + ".read").concat("products.create", "products.update", "content.update");
  const writes = [];
  const svg = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 40 40"><circle cx="20" cy="20" r="12"><animate attributeName="r" values="8;16;8" dur="1s" repeatCount="indefinite"/></circle></svg>';
  const svgUrl = "/files/website/animated.svg";
  await page.route(base + svgUrl, route => route.fulfill({ contentType: "image/svg+xml", body: svg,
    headers: { "Content-Security-Policy": "sandbox; default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; frame-ancestors 'none'" }
  }));
  let rejectLogin = true;
  let home = { featuredProductSlug: "" };
  await page.route("**/admin/api/**", route => {
    const path = new URL(route.request().url()).pathname;
    if (rejectLogin && path.endsWith("/auth/login")) {
      rejectLogin = false;
      return route.fulfill({ status: 403, contentType: "text/plain", body: "Invalid CORS request" });
    }
    let data = [];
    if (path.endsWith("/website/media") && route.request().method() === "POST") {
      data = { id: 3, url: svgUrl, fileName: "animated.svg", contentType: "image/svg+xml", sizeBytes: svg.length };
    }
    if (path.endsWith("/website/products")) data = [1, 2].map(id => ({
      id, name: "产品" + id, slug: "sample-" + id, status: "DRAFT", contentFormat: "MARKDOWN",
      contentSource: "# 标题", content: '<div class="markdown-body"><h1>标题</h1></div>'
    }));
    if (path.includes("/website/products/") && route.request().method() !== "GET") {
      writes.push({ path, method: route.request().method(), body: route.request().postDataJSON() });
    }
    if (path.startsWith("/admin/api/auth/")) data = { role: "WEBSITE_ADMIN", token: "mock", permissions };
    if (path.endsWith("/formats")) data = { downloadExtensions: [], imageExtensions: [], videoExtensions: [] };
    if (path.endsWith("/site") || path.endsWith("/content")) data = { name: "测试站点" };
    if (path === "/admin/api/website/content") {
      if (route.request().method() === "PUT") home = route.request().postDataJSON();
      data = home;
    }
    return route.fulfill({ json: { code: 0, data } });
  });

  const nav = page.locator(".admin-sidebar nav");
  async function check(tab) {
    await nav.locator('button[aria-current="page"]').waitFor();
    await page.waitForURL(url => url.pathname === "/admin/" + tab && !url.hash);
    const labels = { dashboard: "工作台", content: "首页内容", products: "产品管理", posts: "文章管理",
      pages: "独立页面", media: "媒体库", leads: "咨询线索", redirects: "链接跳转", automation: "API Key", settings: "站点设置" };
    await page.locator(".admin-topbar h1").filter({ hasText: labels[tab] }).waitFor();
    assert.equal(await nav.locator('button[aria-current="page"]').innerText(), labels[tab]);
  }
  await page.goto(base + "/admin#media");
  await page.locator(".admin-login [name=password]").fill("mock");
  await page.locator(".admin-login button[type=submit]").click();
  await page.getByText("请检查反向代理和跨域配置", { exact: false }).waitFor();
  await page.locator(".admin-login [name=password]").fill("mock");
  await page.locator(".admin-login button[type=submit]").click();
  await check("media");
  await nav.getByText("产品管理").click();
  await check("products");
  const handles = page.locator(".product-admin-row .drag-handle");
  await handles.nth(1).waitFor();
  const start = await handles.first().boundingBox(), end = await handles.nth(1).boundingBox();
  await page.mouse.move(start.x + 5, start.y + 5);
  await page.mouse.down();
  await page.mouse.move(end.x + 5, end.y + 5, { steps: 12 });
  await page.mouse.up();
  await page.getByText("产品顺序已更新").first().waitFor({timeout: 5000});
  assert.deepEqual(writes, [{ path: "/admin/api/website/products/order", method: "PATCH", body: { ids: [2, 1] } }]);
  await page.reload();
  await check("products");
  await nav.getByText("产品管理").click();
  await nav.getByText("链接跳转").click();
  await check("redirects");
  await page.goBack();
  await check("products");
  await page.goBack();
  await check("media");
  await page.goForward();
  await check("products");
  await nav.getByText("工作台").click();
  await check("dashboard");
  await page.getByRole("button", { name: "新建产品" }).click();
  await check("products");
  await page.locator("#product-editor-form").waitFor();
  const form = page.locator("#product-editor-form");
  const icon = form.locator(".product-icon-field");
  const file = icon.locator('input[type="file"]');
  assert.match(await file.getAttribute("accept"), /image\/svg\+xml/);
  await file.setInputFiles({ name: "animated.svg", mimeType: "image/svg+xml", buffer: Buffer.from(svg) });
  const preview = icon.locator(".asset-chip img");
  await preview.waitFor({timeout: 8000});
  await preview.evaluate(img => img.decode());
  assert.equal(await preview.getAttribute("src"), svgUrl);
  const appId = form.locator('[name="appId"]');
  const order = form.locator('[name="sortOrder"]');
  await appId.fill("writerfly");
  await order.fill("12");
  for (const width of [1280, 390, 320]) {
    await page.setViewportSize({ width, height: 850 });
    await form.evaluate(() => new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(resolve))));
    const [left, right] = await Promise.all([appId.boundingBox(), order.boundingBox()]);
    assert.ok(left && right && Math.abs(left.y - right.y) < 1, "APP ID and sort order must align at " + width);
    assert.ok(left.x >= 0 && left.x + left.width < right.x && right.x + right.width <= width, "Fields must fit at " + width);
  }
  assert.deepEqual(await form.evaluate(node => {
    const data = new FormData(node);
    return [data.getAll("appId"), data.getAll("sortOrder")];
  }), [["writerfly"], ["12"]]);
  await page.setViewportSize({ width: 1280, height: 850 });
  await page.goBack();
  await check("dashboard");
  await page.locator("#product-editor-form").waitFor({ state: "hidden" });
  for (const key of ["content", "posts", "pages", "settings", "leads", "automation"]) {
    await page.goto(base + "/admin/" + key);
    await check(key);
    if (key === "content") {
      const featured = page.locator('select[name="featuredProductSlug"]');
      await featured.selectOption({ label: "关闭默认推荐" });
      await page.locator(".content-savebar").getByRole("button", { name: "保存", exact: true }).click();
      await page.getByText("首页内容已更新").first().waitFor();
      assert.equal(home.featuredProductSlug, ":off");
      await page.reload();
      assert.equal(await featured.inputValue(), ":off");
    }
  }
  await page.goto(base + "/admin#missing");
  await check("dashboard");
  await page.setViewportSize({ width: 390, height: 844 });
  await page.locator(".mobile-menu").click();
  await nav.getByText("媒体库").click();
  await check("media");
  assert.equal(await page.locator(".mobile-menu").getAttribute("aria-expanded"), "false");
  await page.reload();
  await check("media");
  await page.goBack();
  await check("dashboard");
  permissions = ["media.read"];
  await page.reload();
  await check("media");
  await page.goto(base + "/admin/products");
  await check("media");
  assert.equal(await nav.locator("button").count(), 1);
  assert.deepEqual(errors, []);
  console.log("Admin tab navigation passed");
} finally {
  await browser.close();
}

import assert from "node:assert/strict";
import { chromium } from "playwright";

const baseUrl = process.env.SITE_BASE_URL || "http://127.0.0.1:8888";
const browser = await chromium.launch({ headless: true });
const results = [];

try {
  const response = await fetch(`${baseUrl}/api/site/v1/products`);
  const { data: products } = await response.json();
  assert.ok(products.length, "A published product is required for the SEO check");
  const product = products[0];
  const productPath = `/product/${product.slug}`;

  const noJs = await browser.newContext({ javaScriptEnabled: false });
  const page = await noJs.newPage();
  const sitemapResponse = await fetch(`${baseUrl}/sitemap.xml`);
  assert.equal(sitemapResponse.status, 200, "Sitemap must be reachable");
  const sitemap = await sitemapResponse.text();
  const sitemapPaths = [...sitemap.matchAll(/<loc>https?:\/\/[^/]+([^<]*)<\/loc>/g)].map(match => match[1] || "/");
  assert.ok(sitemapPaths.length, "Sitemap must contain public URLs");
  for (const path of sitemapPaths) {
    const document = await page.goto(`${baseUrl}${path}`);
    assert.equal(document.status(), 200, `${path} must return HTTP 200`);
    assert.equal(await page.locator("#seo-content").isVisible(), true, `${path} must expose readable content without JavaScript`);
    assert.equal(await page.locator("#seo-content h1").count(), 1, `${path} must have one crawler-visible H1`);
    assert.equal(await page.locator("title").count(), 1, `${path} must have one title`);
    assert.equal(await page.locator('meta[name="description"]').count(), 1, `${path} must have one description`);
    assert.ok((await page.locator('meta[name="description"]').getAttribute("content"))?.trim(), `${path} description must not be empty`);
    assert.equal(await page.locator('link[rel="canonical"]').count(), 1, `${path} must have one canonical`);
  }
  for (const item of products) {
    const document = await page.goto(`${baseUrl}/product/${item.slug}`);
    assert.equal(document.status(), 200);
    assert.equal(await page.locator("#seo-content h1").textContent(), item.name);
    assert.equal(await page.locator("#seo-content").isVisible(), true);
    assert.equal(await page.locator("title").count(), 1);
    assert.equal(await page.locator('link[rel="canonical"]').count(), 1);
  }
  await page.goto(baseUrl);
  assert.equal(await page.locator(`#seo-content a[href="${productPath}"]`).count(), 1);
  await noJs.close();
  results.push({ check: "all sitemap URLs have crawler-readable content and complete metadata", count: sitemapPaths.length });
  results.push({ check: "published products readable without JavaScript", count: products.length });

  const context = await browser.newContext();
  const delayedScripts = await context.newPage();
  await delayedScripts.route("**/official-app/_next/**/*.js", route => route.abort());
  await delayedScripts.goto(baseUrl, { waitUntil: "networkidle" });
  assert.equal(await delayedScripts.locator("#seo-content").isVisible(), false, "Text fallback must never flash before hydration");
  assert.equal(await delayedScripts.locator(".route-loading[role=status]").isVisible(), true, "The loading view must render without client bundles");
  assert.equal(await delayedScripts.locator("html[data-site-ready]").count(), 0);
  await delayedScripts.close();
  results.push({ check: "styled first paint with client bundles blocked", passed: true });
  const slowPage = await context.newPage();
  let contentRequests = 0;
  await slowPage.route("**/api/site/v1/**", async route => {
    contentRequests++;
    await new Promise(resolve => setTimeout(resolve, 1500));
    await route.continue();
  });
  await slowPage.goto(baseUrl, { waitUntil: "domcontentloaded" });
  assert.equal(await slowPage.locator("#seo-content").isVisible(), false, "Text fallback must stay hidden while APIs load");
  await slowPage.locator('html[data-site-ready="true"]').waitFor();
  assert.equal(await slowPage.locator(".showcase-hero").isVisible(), true);
  assert.equal(contentRequests, 0, "The homepage must hydrate from its embedded content");
  await slowPage.close();
  results.push({ check: "slow APIs never expose the text fallback", passed: true });
  const interactive = await context.newPage();
  const errors = [];
  interactive.on("pageerror", error => errors.push(error.message));
  for (const viewport of [{ width: 1440, height: 960 }, { width: 390, height: 844 }]) {
    await interactive.setViewportSize(viewport);
    await interactive.goto(`${baseUrl}${productPath}`);
    await interactive.locator('html[data-site-ready="true"]').waitFor();
    assert.equal(await interactive.locator("#seo-content").isVisible(), false);
    assert.equal(await interactive.locator(".product-page h1").textContent(), product.name);
    assert.equal(await interactive.locator(".product-page").isVisible(), true);
    assert.equal(await interactive.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true);
    await interactive.screenshot({ path: `/tmp/lyixi-seo-${viewport.width}.png`, fullPage: true });
  }
  for (const path of ["/", "/product", "/news", "/about"]) {
    await interactive.goto(`${baseUrl}${path}`);
    await interactive.locator('html[data-site-ready="true"]').waitFor();
    assert.equal(await interactive.locator("#seo-content").isVisible(), false);
  }
  assert.deepEqual(errors, [], "Client hydration must not produce errors");
  await context.close();
  results.push({ check: "interactive pages and desktop/mobile handoff", passed: true });

  const unrelatedFailure = await browser.newContext();
  await unrelatedFailure.route("**/api/site/v1/articles**", route => route.abort());
  await unrelatedFailure.route("**/api/site/v1/pages**", route => route.abort());
  await unrelatedFailure.route("**/api/site/v1/site", route => route.abort());
  const independentProduct = await unrelatedFailure.newPage();
  await independentProduct.goto(`${baseUrl}${productPath}`);
  await independentProduct.locator('html[data-site-ready="true"]').waitFor();
  assert.equal(await independentProduct.locator(".product-page h1").textContent(), product.name);
  await unrelatedFailure.close();
  results.push({ check: "product page survives unrelated API failures", passed: true });

  const failedApi = await browser.newContext();
  await failedApi.route("**/api/site/v1/**", route => route.abort());
  const fallback = await failedApi.newPage();
  await fallback.route(`${baseUrl}${productPath}`, async route => {
    const response = await route.fetch();
    const html = (await response.text()).replace(/<script id="site-bootstrap"[^>]*>[\s\S]*?<\/script>/, "");
    await route.fulfill({ status: response.status(), contentType: "text/html; charset=UTF-8", body: html });
  });
  await fallback.goto(`${baseUrl}${productPath}`, { waitUntil: "networkidle" });
  await fallback.locator('html[data-site-failed="true"]').waitFor();
  assert.equal(await fallback.locator("#seo-content").isVisible(), true);
  assert.equal(await fallback.locator("#seo-content h1").textContent(), product.name);
  await failedApi.close();
  results.push({ check: "content remains visible when APIs fail", passed: true });
  console.log(JSON.stringify(results, null, 2));
} finally {
  await browser.close();
}

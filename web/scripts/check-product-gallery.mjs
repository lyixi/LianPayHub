import assert from "node:assert/strict";
import { chromium } from "playwright";

const base = process.env.CHECK_BASE_URL || "http://127.0.0.1:8888";
const path = "/product/gallery-check";
const sizes = [[1920,1080], [900,1600], [800,800], [2400,600], [400,1700]];
const gallery = sizes.map((_, id) => ({ id, url: `/gallery-check/${id}.svg` }));
const product = { id: 1, slug: "gallery-check", name: "图片画廊", mediaJson: JSON.stringify(gallery) };
const data = { path, site: { name: "画廊测试" }, products: [product], articles: [], pages: [] };
const browser = await chromium.launch({ executablePath: process.env.CHROME_BIN });
try {
  const page = await browser.newPage();
  const shell = await (await page.request.get(base)).text();
  await page.route(base + path, route => route.fulfill({
    contentType: "text/html",
    body: shell.replace(/<script[^>]*id="site-bootstrap"[^>]*>.*?<\/script>/s,
      () => `<script id="site-bootstrap" type="application/json">${JSON.stringify(data)}</script>`),
  }));
  await page.route("**/gallery-check/*.svg", route => {
    const index = Number(route.request().url().split("/").pop().split(".")[0]);
    const [width, height] = sizes[index];
    return route.fulfill({ contentType: "image/svg+xml", body:
      `<svg xmlns="http://www.w3.org/2000/svg" width="${width}" height="${height}"><rect width="100%" height="100%" fill="#285347"/></svg>` });
  });
  // Keep the first two images pending while the user moves past them.
  let release;
  const stalled = new Promise(resolve => { release = resolve; });
  const slow = "**/gallery-check/{0,1}.svg";
  await page.route(slow, async route => {
    await stalled;
    await route.fallback();
  });
  await page.goto(base + path, { waitUntil: "domcontentloaded" });
  const thumbs = page.locator(".detail-gallery-thumbs button");
  const selected = () => thumbs.evaluateAll(items => items.findIndex(item => item.getAttribute("aria-current") === "true"));
  const next = page.getByRole("button", { name: "下一张" });
  await next.click();
  assert.equal(await selected(), 1);
  const stage = page.locator(".detail-gallery-stage");
  assert.equal(await stage.getAttribute("aria-busy"), "true");
  assert.equal(await stage.locator(":scope > :not(img)").count(), 0);
  assert.equal((await stage.textContent()).trim(), "");
  await page.getByRole("button", { name: "上一张" }).click();
  assert.equal(await selected(), 0);
  await next.click();
  await next.click();
  assert.equal(await selected(), 2);
  await page.locator('.detail-gallery-stage[aria-busy="false"] .detail-gallery-current[data-gallery-index="2"]').waitFor();
  await thumbs.nth(1).click();
  assert.equal(await stage.getAttribute("aria-busy"), "true");
  assert(await stage.locator('.detail-gallery-current[data-gallery-index="2"]').isVisible());
  assert.equal(await stage.locator(":scope > :not(img)").count(), 0);
  assert.equal(await selected(), 1);
  await thumbs.nth(3).click();
  assert.equal(await selected(), 3);
  await page.locator('.detail-gallery-stage[aria-busy="false"] .detail-gallery-current[data-gallery-index="3"]').waitFor({ timeout: 6000 });
  release();
  await page.waitForLoadState("load");
  await page.waitForFunction(() => document.querySelectorAll(".detail-gallery-thumbs img[data-ready]").length === 5);
  await page.unroute(slow);
  assert.equal(await selected(), 3);
  const check = async index => {
    const current = page.locator(`.detail-gallery-current[data-gallery-index="${index}"]`);
    await current.waitFor();
    const box = await current.evaluate(async img => {
      await img.decode();
      await new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(resolve)));
      const stage = img.parentElement;
      await Promise.all(stage.getAnimations({ subtree: true }).map(a => a.finished.catch(() => {})));
      const rect = img.getBoundingClientRect();
      return [rect.width, rect.height, stage.parentElement.clientWidth, innerHeight, document.documentElement.scrollWidth];
    });
    const [w, h, available, viewportHeight, pageWidth] = box;
    const [iw, ih] = sizes[index];
    const scale = Math.min(available / iw, viewportHeight * .72 / ih, 900 / ih);
    assert(Math.abs(w - iw * scale) < 1 && Math.abs(h - ih * scale) < 1, JSON.stringify({ index, box }));
    assert(pageWidth <= page.viewportSize().width);
  };
  for (const [width, height] of [[390,844], [1440,900], [844,390], [320,640]]) {
    await page.setViewportSize({ width, height });
    for (let i = 0; i < gallery.length; i++) {
      await thumbs.nth(i).click();
      await check(i);
    }
    const previews = await thumbs.locator("img").evaluateAll(images => images.map(img => ({
      fit: getComputedStyle(img).objectFit, width: img.clientWidth, visible: getComputedStyle(img).visibility,
    })));
    assert(previews.every(item => item.fit === "contain" && item.visible === "visible"));
    assert(previews[0].width > previews[2].width && previews[2].width > previews[1].width, JSON.stringify(previews));
  }
  for (const [name, target] of [["下一张", 0], ["上一张", 4]]) {
    const button = page.getByRole("button", { name });
    await button.hover();
    await button.evaluate(el => Promise.all(el.getAnimations({ subtree: true }).map(a => a.finished.catch(() => {}))));
    const background = () => button.evaluate(el => getComputedStyle(el).backgroundColor);
    const idle = await background();
    await page.mouse.down();
    assert.notEqual(await background(), idle);
    await page.mouse.up();
    await button.evaluate(el => Promise.all(el.getAnimations().map(a => a.finished.catch(() => {}))));
    await check(target);
    assert.equal(await background(), idle);
  }
  await page.emulateMedia({ reducedMotion: "reduce" });
  await page.getByRole("button", { name: "下一张" }).click();
  await check(0);
  await thumbs.evaluateAll(items => [2, 4, 1].forEach(i => items[i].click()));
  await check(1);
  assert.equal(await page.locator(".detail-gallery-previous").count(), 0);
  await page.route("**/gallery-check/broken.png", route => route.fulfill({ status: 404 }));
  product.mediaJson = JSON.stringify([gallery[0], { id: 9, url: "/gallery-check/broken.png" }]);
  await page.reload();
  await check(0);
  await thumbs.nth(1).click();
  await page.locator(".detail-gallery-error").waitFor();
  await check(0);
  product.mediaJson = JSON.stringify(gallery.slice(0, 1));
  await page.reload();
  await check(0);
  assert.equal(await thumbs.count(), 0);
  product.mediaJson = "[]";
  await page.reload();
  await page.locator(".detail-app").waitFor();
  console.log("Product gallery checks passed");
} finally {
  await browser.close();
}

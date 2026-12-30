import assert from "node:assert/strict";
import { chromium } from "playwright";

const base = process.env.CHECK_BASE_URL || "http://127.0.0.1:8888";
const browser = await chromium.launch({ executablePath: process.env.CHROME_BIN });
try {
  for (const width of [1280, 390]) {
    const page = await browser.newPage({ reducedMotion: "no-preference" });
    const shell = await (await page.request.get(base)).text();
    const products = [1, 2, 3].map(id => ({
      id, name: "产品" + id, slug: "motion-" + id, tagline: "过渡测试",
      coverUrl: "/cover.svg", iconUrl: id === 3 ? null : "/icon.svg",
    }));
    const data = { path: "/", site: { name: "测试", featuredProductSlug: ":off" }, products, articles: [], pages: [] };
    await page.route(base + "/", route => route.fulfill({
      contentType: "text/html",
      body: shell.replace(/<script[^>]*id="site-bootstrap"[^>]*>.*?<\/script>/s,
        () => `<script id="site-bootstrap" type="application/json">${JSON.stringify(data)}</script>`),
    }));
    for (const file of ["cover", "icon"]) {
      await page.route(base + "/" + file + ".svg", route => route.fulfill({
        contentType: "image/svg+xml",
        body: `<svg xmlns="http://www.w3.org/2000/svg" width="${file === "cover" ? 160 : 90}" height="90"><rect width="100%" height="100%" fill="#238b62"/></svg>`,
      }));
    }
    await page.addInitScript(() => {
      const start = document.startViewTransition.bind(document);
      window.captures = [];
      document.startViewTransition = update => {
        const transition = start(update);
        transition.ready.then(() => {
          const animations = document.getAnimations().filter(a => a.effect?.pseudoElement?.includes("product-"));
          const frames = {};
          for (const a of animations) {
            const tag = a.effect.pseudoElement;
            if (tag.includes("group") || a.animationName === "product-corners")
              frames[tag] = { duration: a.effect.getTiming().duration, values: a.effect.getKeyframes().map(k => k.borderTopLeftRadius ?? k.transform) };
          }
          window.captures.push({ frames, from: document.documentElement.style.getPropertyValue("--product-corners-from"),
            to: document.documentElement.style.getPropertyValue("--product-corners-to") });
        });
        window.done = transition.finished;
        return transition;
      };
    });
    await page.setViewportSize({width, height: 900});
    await page.goto(base, { waitUntil: "domcontentloaded" });
    const card = page.locator('[data-product-slug="motion-2"]');
    await card.scrollIntoViewIfNeeded();
    await card.evaluate(el => Promise.all([...el.querySelectorAll("img")].map(img => img.decode())));
    await card.click();
    await page.locator(".product-hero .product-icon").waitFor();
    await page.evaluate(() => window.done);
    await page.goBack();
    await card.waitFor();
    await page.evaluate(() => window.done);
    const captures = await page.evaluate(() => window.captures);

    assert.equal(captures.length, 2);
    for (const { frames } of captures) {
      for (const part of ["icon", "title", "image"]) {
        const group = frames[`::view-transition-group(product-${part})`];
        assert.equal(group.duration, 560);
        assert.notEqual(group.values[0], group.values.at(-1));
      }
      const corners = frames["::view-transition-image-pair(product-image)"];
      assert.equal(corners.duration, 560);
      assert.notEqual(corners.values[0], corners.values.at(-1));
    }
    assert.equal(captures[0].from, captures[1].to);
    assert.match(captures[1].to, /^[1-9]\d*px [1-9]\d*px 0px 0px$/);
    assert.equal(captures[1].from, "8px");
    assert.equal(await page.evaluate(() => document.documentElement.style.getPropertyValue("--product-corners-to")), "");
    await page.close();
    console.log(width, "Product icon, title and rounded image transitions passed");
  }
} finally {
  await browser.close();
}

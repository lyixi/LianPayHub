import assert from "node:assert/strict";
import { chromium } from "playwright";

const base = process.env.CHECK_BASE_URL || "http://127.0.0.1:8888";
const browser = await chromium.launch({ executablePath: process.env.CHROME_BIN });
try {
  const page = await browser.newPage({ reducedMotion: "reduce" });
  const shell = await (await page.request.get(base)).text();
  const slides = [
    { title: "产品展示", description: "一段简短的产品介绍", imageUrl: "/brand/favicon.png" },
    { title: "一段需要在手机上换行显示的产品标题", description: "较长的文案也要完整显示。".repeat(6) },
  ];
  const site = { name: "布局测试", heroActionLabel: "了解更多", heroCarouselJson: JSON.stringify(slides) };
  const data = { path: "/", site, products: [], articles: [], pages: [] };
  await page.route(base + "/", route => route.fulfill({
    contentType: "text/html",
    body: shell.replace(/<script[^>]*id="site-bootstrap"[^>]*>.*?<\/script>/s,
      () => `<script id="site-bootstrap" type="application/json">${JSON.stringify(data)}</script>`),
  }));
  for (const width of [320, 390, 430, 620, 768]) {
    await page.setViewportSize({ width, height: 1024 });
    await page.goto(base, { waitUntil: "domcontentloaded" });
    const banner = page.locator("#preview");
    const next = banner.getByRole("button", { name: "下一张" });
    await next.waitFor();
    const short = await banner.boundingBox();
    assert.ok(short.height <= (width <= 620 ? 240 : 300), `excessive height at ${width}px`);
    for (const slide of slides) {
      await banner.getByText(slide.title, { exact: true }).waitFor();
      const box = await banner.boundingBox();
      const link = await banner.locator(".showcase-feature-copy a").boundingBox();
      const controls = await banner.locator(".showcase-feature-index").boundingBox();
      assert.ok(link.y + link.height <= box.y + box.height);
      assert.ok(link.y + link.height <= controls.y || link.x + link.width <= controls.x);
      assert.equal(await banner.evaluate(el => el.scrollWidth > el.clientWidth), false);
      if (slide === slides[0]) await next.click();
    }
  }
  console.log("Portrait homepage banner checks passed");
} finally {
  await browser.close();
}

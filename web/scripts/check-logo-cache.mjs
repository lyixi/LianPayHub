import { chromium } from "playwright";
import assert from "node:assert/strict";

const base = process.env.CHECK_BASE_URL || "http://127.0.0.1:8888";
const browser = await chromium.launch({ executablePath: process.env.CHROME_BIN });
try {
  const page = await browser.newPage({ reducedMotion: "reduce" });
  // Keep the first two logos visible together after scrolling.
  await page.setViewportSize({width:1280, height:1400});
  const key = "lyixi.logo-hues.v2";
  await page.addInitScript(() => {
    window.reads = 0;
    window.framesRead = [];
    const read = CanvasRenderingContext2D.prototype.getImageData;
    CanvasRenderingContext2D.prototype.getImageData = function (...args) {
      if (this.canvas.width === 192 && this.canvas.height === 192) window.reads++;
      const pixels = read.apply(this, args);
      if (this.canvas.width === 192) {
        const [red, , blue] = pixels.data;
        if (red !== blue) window.framesRead.push(red > blue ? "30" : "265");
      }
      return pixels;
    };
  });
  const products = ["/red.svg", "/gray.svg", null, "/missing.svg"].map((iconUrl, id) => ({
    id: id + 1, name: "Test " + id, slug: "test-" + id, iconUrl, accentColor: id === 2 ? null : "#123fcb"
  }));
  // Spring embeds the initial catalog to avoid a separate HTTP request.
  await page.route(base + "/", async route => {
    const response = await route.fetch();
    const body = (await response.text()).replace(/(<script id="site-bootstrap"[^>]*>)(.*?)(<\/script>)/s,
      (_, start, json, end) => start + JSON.stringify({ ...JSON.parse(json), products }) + end);
    await route.fulfill({ response, body });
  });
  await page.route("**/api/site/v1/products", route => route.fulfill({ json: { code: 0, data: products } }));
  for (const color of ["red", "gray", "lime"]) {
    await page.route(base + "/" + color + ".svg", route => route.fulfill({
      contentType: "image/svg+xml",
      body: `<svg xmlns="http://www.w3.org/2000/svg" width="32" height="32"><rect width="32" height="32" fill="${color}"/></svg>`
    }));
  }
  await page.route(base + "/missing.svg", route => route.abort());
  const cards = page.locator(".landing-home .product-catalog > a");
  await page.route("**/files/website/test.svg?*", route => {
    const revision = new URL(route.request().url()).searchParams.get("v");
    const ink = revision === "1" ? "red" : "lime";
    return route.fulfill({ contentType: "image/svg+xml",
      body: `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 192 192"><path stroke="${ink}" stroke-width="1" d="M10 95.5H180"/></svg>` });
  });
  async function check(count, expectedHue) {
    await page.goto(base, { waitUntil: "networkidle" });
    await cards.last().waitFor({ timeout: 8000 });
    await cards.first().evaluate(el => el.scrollIntoView({block:"start", behavior:"instant"}));
    await page.waitForFunction(hue => document.querySelector(".landing-home .product-catalog > a")
      ?.style.getPropertyValue("--logo-hue") === hue, expectedHue, {timeout:5000});
    await cards.nth(1).scrollIntoViewIfNeeded();
    await page.waitForFunction(() => document.querySelectorAll(".landing-home .product-catalog > a")[1]
      ?.style.getPropertyValue("--logo-hue"), null, {timeout:5000});
    const hues = await cards.evaluateAll(nodes => nodes.map(node => node.style.getPropertyValue("--logo-hue")));
    assert.equal(hues[0], expectedHue);
    assert.equal(hues[2], "");
    assert.equal(hues[3], "");
    assert.ok(Number(hues[1]) > 240);
    assert.equal(await page.evaluate(() => window.reads), count);
  }
  await check(3, "30");
  await check(0, "30");
  products[0].iconUrl = "/lime.svg";
  await check(2, "140");
  products[0].iconUrl = "/files/website/test.svg";
  products[0].updatedAt = "1";
  await check(2, "30");
  products[0].updatedAt = "2";
  await check(2, "140");
  await check(0, "140");
  await page.evaluate(key => {
    const rows = JSON.parse(localStorage.getItem(key));
    for (const [, entry] of rows) entry.expires = 0;
    localStorage.setItem(key, JSON.stringify(rows));
  }, key);
  await check(3, "140");
  await page.addInitScript(() => Object.defineProperty(window, "localStorage", {
    get() { throw new Error("Storage unavailable"); }
  }));
  await check(3, "140");
  products[0].iconUrl = "/animated.svg";
  await page.route(base + "/animated.svg", route => route.fulfill({contentType:"image/svg+xml",
    body: '<svg xmlns="http://www.w3.org/2000/svg" width="64" height="64"><rect width="64" height="64" fill="red"><set attributeName="fill" to="blue" begin="0.1s" fill="freeze"/></rect></svg>'}));
  await page.goto(base, {waitUntil:"networkidle"});
  await cards.first().evaluate(el => el.scrollIntoView({block:"start", behavior:"instant"}));
  await page.waitForFunction(() => document.querySelector(".landing-home .product-catalog > a")
    ?.style.getPropertyValue("--logo-hue"), null, {timeout:5000});
  await cards.nth(1).scrollIntoViewIfNeeded();
  await page.waitForFunction(() => window.reads === 3, null, {timeout:5000});
  const animated = await cards.first().evaluate(el => el.style.getPropertyValue("--logo-hue"));
  // The SVG clock may have advanced before sampling starts. Check the
  // actual frames, not the wall clock of the test runner.
  const frames = await page.evaluate(() => window.framesRead);
  assert.equal(frames.length, 2);
  const fallback = await cards.nth(1).evaluate(el => el.style.getPropertyValue("--logo-hue"));
  assert.equal(animated, frames[0] === frames[1] ? frames[0] : fallback);
  console.log("Animated SVG frames", frames);
  console.log("Logo cache checks passed");
} finally {
  await browser.close();
}

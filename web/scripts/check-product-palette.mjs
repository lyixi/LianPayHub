import { chromium } from "playwright";
import assert from "node:assert/strict";

const base = process.env.CHECK_BASE_URL || "http://127.0.0.1:8888";
const browser = await chromium.launch({ executablePath: process.env.CHROME_BIN });
try {
  const page = await browser.newPage({ reducedMotion: "reduce", viewport: {width: 390, height: 844} });
  const png = await page.evaluate(() => {
    const canvas = document.createElement("canvas");
    canvas.width = canvas.height = 512;
    const ctx = canvas.getContext("2d");
    ctx.fillStyle = "rgba(255, 0, 0, 0.08)";
    ctx.fillRect(0, 0, 512, 512);
    ctx.fillStyle = "blue";
    ctx.fillRect(50, 256, 400, 2);
    return canvas.toDataURL().split(",")[1];
  });
  await page.route(base + "/fine.png", route => route.fulfill({contentType:"image/png", body:Buffer.from(png,"base64")}));
  const product = {id:1, slug:"sample", name:"Sample", iconUrl:"/fine.png", content:'<p>Body <a href="/">Link</a></p>',
    actions:[{label:"Open", type:"LINK", url:"/"}]};
  // Use the exported shell, independent of the server's published products.
  await page.route(base + "/product/sample", async route => {
    const response = await route.fetch({url: base + "/"});
    const body = (await response.text()).replace(/(<script id="site-bootstrap"[^>]*>)(.*?)(<\/script>)/s,
      (_, start, json, end) => start + JSON.stringify({...JSON.parse(json), path:"/product/sample", products:[product]}) + end);
    await route.fulfill({response, body});
  });
  await page.goto(base + "/product/sample", {waitUntil:"networkidle"});
  const productPage = page.locator(".product-page");
  await productPage.waitFor({timeout:8000});
  await page.locator(".product-page[data-logo-tint]").waitFor({timeout:6000});
  const hue = await productPage.evaluate(el => Number(el.style.getPropertyValue("--logo-hue")));
  assert.ok(hue > 255 && hue < 275, "Thin blue PNG stroke should outweigh nearly transparent red pixels");

  // Measure settled colors rather than interpolated frames when sweeping hues.
  await page.addStyleTag({content: "* {transition:none!important}"});
  for (const colorScheme of ["light","dark"]) {
    await page.mouse.move(0,0);
    await page.emulateMedia({colorScheme});
    await page.waitForFunction(mode => getComputedStyle(document.documentElement).colorScheme === mode, colorScheme);
    for (const state of ["rest","hover","press"]) {
      const action = page.locator(".detail-actions a");
      if (state === "hover") await action.hover();
      if (state === "press") await page.mouse.down();
      // Resolve the real CSS (including gamut clipping and color-mix) into sRGB.
      const worst = await productPage.evaluate(el => {
        const canvas = document.createElement("canvas");
        canvas.width = canvas.height = 1;
        const ctx = canvas.getContext("2d", {willReadFrequently:true});
        function luminance(color) {
          ctx.fillStyle = color;
          ctx.fillRect(0, 0, 1, 1);
          const [r,g,b] = Array.from(ctx.getImageData(0,0,1,1).data, n => {
            const v = n / 255;
            return v <= .04045 ? v/12.92 : ((v+.055)/1.055)**2.4;
          });
          return .2126*r + .7152*g + .0722*b;
        }
        function contrast(ink, bg) {
          const a = luminance(ink), b = luminance(bg);
          return (Math.max(a,b)+.05)/(Math.min(a,b)+.05);
        }
        const css = selector => getComputedStyle(el.querySelector(selector));
        const paper = getComputedStyle(document.body).backgroundColor;
        let min = Infinity;
        const original = el.style.getPropertyValue("--logo-hue");
        for (let h=0; h<360; h++) {
          el.style.setProperty("--logo-hue",String(h));
          min = Math.min(min,
            contrast(css(".detail-actions a").color, css(".detail-actions .glass").backgroundColor),
            contrast(css(".rich-text-content a").color, paper));
        }
        el.style.setProperty("--logo-hue",original);
        return min;
      });
      console.log(colorScheme, state, worst.toFixed(2));
      assert.ok(worst >= 4.5);
      if (state === "press") {
        await page.mouse.move(0,0);
        await page.mouse.up();
      }
    }
  }
} finally {
  await browser.close();
}

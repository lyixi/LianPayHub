import assert from "node:assert/strict";
import { chromium } from "playwright";

const base = process.env.CHECK_BASE_URL || "http://127.0.0.1:8888";
const browser = await chromium.launch({ executablePath: process.env.CHROME_BIN });
try {
  const page = await browser.newPage({ reducedMotion: "reduce" });
  const sizes = { portrait: [880, 4400], wide: [2300, 920], small: [64, 40], icon: [100, 100], badge: [140, 32] };
  for (const [name, [width, height]] of Object.entries(sizes)) {
    await page.route(base + "/" + name + ".svg", route => route.fulfill({
      contentType: "image/svg+xml",
      body: `<svg xmlns="http://www.w3.org/2000/svg" width="${width}" height="${height}"><rect width="100%" height="100%" fill="teal"/></svg>`,
    }));
  }
  const content = `<div class="markdown-body">
    <p>标题\n<a href="/"><img src="/portrait.svg" alt="portrait"></a>\n说明</p>
    <p><img src="/wide.svg" alt="wide"></p>
    <p><img src="/small.svg" width="900" height="500" alt="small"></p>
    <p>按钮 <strong><img src="/icon.svg" alt="icon"></strong> 及 <a href="/"><img src="/badge.svg" alt="badge"></a> 示例</p>
  </div>`;
  const product = { id: 1, slug: "sample", name: "Sample", content };
  await page.route(base + "/product/sample", async route => {
    const response = await route.fetch({ url: base + "/" });
    const body = (await response.text()).replace(/(<script id="site-bootstrap"[^>]*>)(.*?)(<\/script>)/s,
      (_, start, json, end) => start + JSON.stringify({ ...JSON.parse(json), path: "/product/sample", products: [product] }) + end);
    await route.fulfill({ response, body });
  });
  await page.goto(base + "/product/sample", { waitUntil: "networkidle" });
  const article = page.locator(".rich-text-content .markdown-body");
  await article.waitFor({ timeout: 8000 });
  await article.evaluate(el => Promise.all([...el.querySelectorAll("img")].map(image => image.decode())));
  await page.addStyleTag({content: "* { transition: none !important }"});
  for (const [width, height] of [[1280, 800], [1440, 900], [1920, 1440], [390, 844], [320, 568]]) {
    await page.setViewportSize({ width, height });
    for (const theme of ["compact", "editorial", "classic"]) {
      const aligned = await article.evaluate((el, theme) => {
        document.documentElement.dataset.markdownTheme = theme;
        const gallery = document.querySelector(".detail-visual").getBoundingClientRect();
        return [el.parentElement, el, el.querySelector("p")].every(node => {
          const rect = node.getBoundingClientRect();
          return Math.abs(rect.left - gallery.left) < 1 && Math.abs(rect.right - gallery.right) < 1;
        });
      }, theme);
      assert.ok(aligned, `Product text and gallery should align at ${width}px in ${theme}`);
    }
    const metrics = await article.evaluate(el => [...el.querySelectorAll("img")].map(img => {
      const css = getComputedStyle(img);
      const rect = img.getBoundingClientRect();
      return { name: img.alt, width: rect.width, height: rect.height, max: el.clientWidth,
        display: css.display, em: parseFloat(css.fontSize), margin: css.marginTop };
    }));
    assert.equal(metrics.length, 5);
    for (const item of metrics) {
      const [w, h] = sizes[item.name];
      const inline = ["icon", "badge"].includes(item.name);
      const limit = inline ? 1.45 * item.em : Math.min(height * .75, 860);
      const scale = Math.min(1, item.max / w, limit / h);
      assert.ok(Math.abs(item.height - h * scale) < 1 && Math.abs(item.width - w * scale) < 1, JSON.stringify(item));
      assert.equal(item.display, inline ? "inline-block" : "block");
      if (inline) assert.equal(item.margin, "0px");
    }
    assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
    console.log(width, metrics.map(i => i.name + "=" + Math.round(i.width) + "x" + Math.round(i.height)).join(", "));
  }
} finally {
  await browser.close();
}

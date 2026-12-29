import { chromium } from "playwright";

const base = process.env.CHECK_BASE_URL || "http://127.0.0.1:8888";
const browser = await chromium.launch({ headless: true });
const page = await browser.newPage({ viewport: { width: 390, height: 844 } });
const slug = `markdown-check-${Date.now()}`;
const source = `# Markdown 验收\n\n**原文保留**\n\n| 项目 | 结果 |\n| --- | --- |\n| 主题 | 可变 |`;
let token;
let article;
let originalSite;

async function api(path, options = {}) {
  const response = await page.request.fetch(`${base}${path}`, {
    ...options,
    headers: { Authorization: `Bearer ${token}`, ...(options.data ? { "Content-Type": "application/json" } : {}), ...options.headers },
  });
  const body = await response.json();
  if (!response.ok() || body.code !== 0) throw new Error(`${path}: ${body.message || response.status()}`);
  return body.data;
}

try {
  await page.goto(`${base}/admin/`, { waitUntil: "networkidle" });
  await page.getByRole("button", { name: "验证并进入" }).click();
  await page.locator(".admin-shell").waitFor();
  token = await page.evaluate(() => localStorage.getItem("websiteAdminToken"));
  originalSite = await api("/admin/api/website/site");
  await page.getByRole("button", { name: "展开导航" }).click();
  await page.locator(".admin-sidebar nav").getByRole("button", { name: "文章管理" }).click();
  await page.getByRole("button", { name: "撰写文章" }).click();
  const createEditor = page.locator(".article-drawer");
  await createEditor.locator('input[name="title"]').fill("Markdown 验收");
  await createEditor.locator('input[name="slug"]').fill(slug);
  await createEditor.getByRole("button", { name: "Markdown 源码" }).click();
  await createEditor.locator(".rich-source-editor").fill(source);
  await createEditor.locator('button[type="submit"]').click();
  await createEditor.waitFor({ state: "hidden" });
  article = (await api("/admin/api/website/articles")).find(item => item.slug === slug);
  if (!article || article.contentSource !== source || article.contentFormat !== "MARKDOWN" || !article.content.includes("<table>")) throw new Error("Pasted Markdown was not stored and rendered correctly");

  await page.reload({ waitUntil: "networkidle" });
  await page.getByRole("button", { name: "展开导航" }).click();
  await page.locator(".admin-sidebar nav").getByRole("button", { name: "文章管理" }).click();
  const row = page.locator(".posts-table .admin-row").filter({ hasText: slug });
  await row.locator("button[title='编辑']").click();
  const editor = page.locator(".article-drawer");
  const sourceEditor = editor.locator(".rich-source-editor");
  await sourceEditor.waitFor();
  if (await sourceEditor.inputValue() !== source) throw new Error("Admin editor did not restore Markdown source");
  if (await editor.locator(".rich-toolbar:visible").count()) throw new Error("Rich toolbar should be hidden in source mode");
  await sourceEditor.fill(`${source}\n\n第二次编辑`);
  await editor.locator("button[type='submit']").click();
  await editor.waitFor({ state: "hidden" });
  article = (await api("/admin/api/website/articles")).find(item => item.slug === slug);
  if (!article || article.contentSource !== `${source}\n\n第二次编辑` || article.status !== "PUBLISHED") throw new Error("Edited Markdown was not saved and published");

  await page.goto(`${base}/news/${slug}`, { waitUntil: "networkidle" });
  const markdown = page.locator(".rich-text-content .markdown-body");
  await markdown.waitFor();
  if (await markdown.locator("table").count() !== 1 || await markdown.getByText("第二次编辑").count() !== 1) throw new Error("Published Markdown is incomplete");
  await api("/admin/api/website/site", { method: "PUT", data: { ...originalSite, markdownTheme: "compact" } });
  await page.reload({ waitUntil: "networkidle" });
  await page.locator('html[data-markdown-theme="compact"]').waitFor();
  const compact = await page.locator(".markdown-body").evaluate(element => getComputedStyle(element).fontSize);
  await api("/admin/api/website/site", { method: "PUT", data: { ...originalSite, markdownTheme: "editorial" } });
  await page.reload({ waitUntil: "networkidle" });
  await page.locator('html[data-markdown-theme="editorial"]').waitFor();
  const editorial = await page.locator(".markdown-body").evaluate(element => getComputedStyle(element).fontSize);
  if (compact !== "14px" || editorial !== "17px") throw new Error(`Theme did not affect published Markdown: compact=${compact}, editorial=${editorial}`);
  if (await page.evaluate(() => document.documentElement.scrollWidth > innerWidth)) throw new Error("Mobile page overflows horizontally");
  console.log(JSON.stringify({ slug, sourcePreserved: true, edited: true, published: true, compact, editorial, mobileOverflow: false }));
} finally {
  if (token && originalSite) await api("/admin/api/website/site", { method: "PUT", data: originalSite }).catch(error => { console.error("Theme restore failed", error); process.exitCode = 1; });
  if (token && article) await api(`/admin/api/website/articles/${article.id}`, { method: "DELETE" }).catch(error => { console.error("Test article cleanup failed", error); process.exitCode = 1; });
  await browser.close();
}

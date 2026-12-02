"use client";

import { ArrowRight, ArrowUpRight, FileText, Link2, Sparkles, StickyNote } from "lucide-react";
import { motion, useReducedMotion } from "framer-motion";
import { Glass } from "./glass";
import { ProductIcon } from "./product-icon";
import { getProductCoverUrl, type Article, type Product, type SiteContent } from "@/lib/site-api";

const easeOut = [.16, 1, .3, 1] as const;
const revealViewport = { once: true, margin: "-8%" };
const sectionReveal = { initial: { opacity: .96, y: 12 }, whileInView: { opacity: 1, y: 0 }, viewport: revealViewport, transition: { duration: .58, ease: easeOut } };
const productReveal = { initial: { opacity: .97, y: 16 }, whileInView: { opacity: 1, y: 0 }, viewport: revealViewport, transition: { duration: .64, ease: easeOut } };
const editorialReveal = { initial: { opacity: .94 }, whileInView: { opacity: 1 }, viewport: revealViewport, transition: { duration: .48, ease: easeOut } };

function ProductVisual({ product, compact = false }: { product: Product; compact?: boolean }) {
  const media = getProductCoverUrl(product);
  const floating = /悬浮|桌面/.test(`${product.name} ${product.tagline}`);
  const writing = product.slug === "writing-world";
  return <div data-product-name={product.name} className={`product-visual ${writing ? "visual-writing" : media ? "has-product-media" : floating ? "visual-floating" : "visual-generic"} ${compact ? "is-compact" : ""}`}>
    {writing ? <div className="writing-demo" aria-label="写作天下创作界面示意"><div className="writing-demo-bar"><span>写作天下</span><span>创作工作区</span></div><div className="writing-demo-paper"><small>北境来信 · 第一章</small><strong>{product.previewChapter || "没有寄出的信"}</strong><p>{product.previewExcerpt || "雨是在傍晚停的。积水沿着屋檐落下，像一段迟迟不肯结束的省略号。"}</p></div><div className="writing-demo-assist"><Sparkles size={15}/><span>写作辅助</span></div></div> : media ? <img src={media} loading="lazy" decoding="async" alt={`${product.name} 产品封面`} /> : floating ? <div className="floating-demo" aria-label="悬浮宇宙桌面画布示意"><div className="floating-demo-bar"><span>悬浮宇宙</span><span>● ● ●</span></div><div className="floating-demo-items"><div><FileText size={23}/><span>我的资料</span></div><div><Link2 size={23}/><span>常用网址</span></div><div><StickyNote size={23}/><span>随手记</span></div></div></div> : <div className="product-generic"><span>LYIXI PRODUCT</span><strong>{product.name}</strong></div>}
  </div>;
}

export function ProductBento({ products, site }: { products: Product[]; site: SiteContent }) {
  const reveal = useReducedMotion() ? { initial: false as const } : sectionReveal;
  const cardReveal = useReducedMotion() ? { initial: false as const } : productReveal;
  return <section className="products-section" id="products"><motion.header {...reveal}><h2>{site.productsHeading || "让工具融入工作，而不是打断工作。"}</h2><p>{site.productsIntro || "围绕真实工作流持续迭代。"}</p></motion.header><div className={`product-catalog ${products.length === 2 ? "has-two" : ""}`}>
    {products.map((product, index) => index === 0 ? <motion.a href={`/product/${product.slug}`} className="product-feature" key={product.id} {...cardReveal}><Glass variant="hero" interactive className="product-glass"><div className="product-copy"><span>{String(index + 1).padStart(2,"0")} / {product.tagline}</span><div><h3 className="product-name"><ProductIcon url={product.iconUrl}/><span>{product.name}</span></h3><p>{product.summary || product.tagline}</p></div><b>探索这款产品 <ArrowRight size={17} /></b></div><ProductVisual product={product} /></Glass></motion.a> : <motion.a href={`/product/${product.slug}`} className="product-item" key={product.id} {...cardReveal}><Glass variant="card" interactive className="product-item-glass"><div className="product-item-copy"><span>{String(index + 1).padStart(2,"0")} / {product.tagline}</span><h3 className="product-name"><ProductIcon url={product.iconUrl}/><span>{product.name}</span></h3><p>{product.summary || product.tagline}</p><b>了解产品 <ArrowRight size={16} /></b></div><ProductVisual product={product} compact /></Glass></motion.a>)}
  </div>{products.length === 0 && <div className="product-empty"><p>产品正在整理中。</p><a href="/about">了解懒一夕 <ArrowRight size={16}/></a></div>}</section>;
}

export function CompanyStory({ site }: { site: SiteContent }) {
  const reveal = useReducedMotion() ? { initial: false as const } : sectionReveal;
  let principles: { title: string; description?: string }[];
  try { const parsed = JSON.parse(site.companyPrinciplesJson || ""); principles = Array.isArray(parsed) ? parsed.filter(item => item?.title) : []; }
  catch { principles = [[site.principleOneTitle, site.principleOneDescription],[site.principleTwoTitle, site.principleTwoDescription],[site.principleThreeTitle, site.principleThreeDescription]].filter(item => item[0]).map(([title, description]) => ({ title: title || "", description })); }
  return <section className={`company-story ${principles.length ? "" : "without-principles"}`} id="company"><motion.div className="company-statement" {...reveal}><h2>{site.companyHeading || "我们相信，真正好的工具会逐渐隐身。"}</h2><p>{site.companyDescription || "懒一夕是一家持续构建效率软件的科技公司。我们关注创作、直播与日常工作中那些反复消耗注意力的问题，并用产品把复杂留在系统里。"}</p><div className="company-links"><a href="/about">了解公司 <ArrowRight size={16}/></a></div></motion.div>{principles.length ? <div className="company-principles">{principles.map((item, index) => <motion.article key={`${item.title}-${index}`} {...reveal}><h3>{item.title}</h3>{item.description && <p>{item.description}</p>}</motion.article>)}</div> : null}</section>;
}

export function Journal({ articles, site }: { articles: Article[]; site: SiteContent }) {
  const reveal = useReducedMotion() ? { initial: false as const } : editorialReveal;
  return <section className="journal" id="journal"><motion.header {...reveal}><h2>{site.journalHeading || "产品持续生长，我们如实记录。"}</h2><a href="/news">全部文章 <ArrowRight size={17} /></a></motion.header>{articles.length ? <div className={`journal-grid ${articles.length === 1 ? "is-single" : ""}`}>{articles.slice(0, 3).map((article) => <motion.a href={`/news/${article.slug}`} className={`journal-card ${article.coverUrl ? "has-cover" : ""}`} key={article.id} {...reveal}>{article.coverUrl && <img src={article.coverUrl} alt="" loading="lazy" decoding="async" />}<span>{article.category}{article.publishedAt || article.updatedAt ? ` · ${String(article.publishedAt || article.updatedAt).slice(0, 10)}` : ""}</span><div><h3>{article.title}</h3><p>{article.excerpt}</p></div><ArrowRight size={19} /></motion.a>)}</div> : <div className="journal-empty"><span>文章即将更新</span><p>产品进展与团队动态将在这里持续发布。</p></div>}</section>;
}

export function SiteFooter({ site, products }: { site: SiteContent; products: Product[] }) {
  const email = site.email || "wxy@iwxyi.com";
  const uniqueProducts = products.filter((product, index) => products.findIndex(item => item.slug === product.slug) === index);
  const footerProducts = uniqueProducts.slice(0, 5);
  return <footer className="footer" id="contact"><div className="footer-inner">
    <div className="footer-lead"><div><h2>一起把想法，<br />做成好工具。</h2><p>{site.contactHeading || "让复杂留在系统里。"}</p></div><a className="footer-mail" href={`mailto:${email}`}>写信给我们 <ArrowUpRight size={20} /></a></div>
    <div className="footer-main"><div className="footer-brand"><b><img src="/brand/favicon.png" alt="" /></b><h3>{site.name || "懒一夕"}</h3></div><nav className="footer-nav" aria-label="页脚导航"><div><span>产品</span>{footerProducts.map(product => <a href={`/product/${product.slug}`} key={product.slug}>{product.name}</a>)}{uniqueProducts.length > footerProducts.length && <a href="/product">查看全部产品</a>}</div><div><span>公司</span><a href="/about">关于我们</a><a href="/culture">企业文化</a><a href="/news">新闻动态</a></div><div><span>联系</span><a href={`mailto:${email}`}>{email}</a>{site.icpNumber && <a href="https://beian.miit.gov.cn">{site.icpNumber}</a>}</div></nav></div>
    <div className="footer-bottom"><small>{site.footerCopyright || "© 2026 懒一夕智能科技"}</small><span>LYIXI · HANGZHOU</span></div>
  </div></footer>;
}

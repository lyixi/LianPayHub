"use client";

import { FileText, Link2, Sparkles, StickyNote } from "lucide-react";
import { motion, useReducedMotion } from "framer-motion";
import type { MouseEvent } from "react";
import { Glass } from "./glass";
import { ProductIcon } from "./product-icon";
import { KineticArrow } from "./kinetic-arrow";
import { getProductCoverUrl, hasText, parseSiteLinks, type Article, type Product, type SiteContent } from "@/lib/site-api";

const easeOut = [.16, 1, .3, 1] as const;
const revealViewport = { once: true, margin: "-8%" };
const sectionReveal = { initial: { opacity: .96, y: 12 }, whileInView: { opacity: 1, y: 0 }, viewport: revealViewport, transition: { duration: .58, ease: easeOut } };
const productReveal = { initial: { opacity: .97, y: 16 }, whileInView: { opacity: 1, y: 0 }, viewport: revealViewport, transition: { duration: .64, ease: easeOut } };
const editorialReveal = { initial: { opacity: .94 }, whileInView: { opacity: 1 }, viewport: revealViewport, transition: { duration: .48, ease: easeOut } };

function ProductVisual({ product, compact = false }: { product: Product; compact?: boolean }) {
  const media = getProductCoverUrl(product);
  return <div data-product-name={product.name} className={`product-visual ${media ? "has-product-media" : "visual-generic"} ${compact ? "is-compact" : ""}`}>
    {media ? <img src={media} loading="lazy" decoding="async" alt={`${product.name} 产品封面`} /> : <div className="product-generic"><strong>{product.name}</strong></div>}
  </div>;
}

export function ProductBento({ products, site, onOpen }: { products: Product[]; site: SiteContent; onOpen?: (event: MouseEvent<HTMLAnchorElement>, product: Product) => void }) {
  const reveal = useReducedMotion() ? { initial: false as const } : sectionReveal;
  const cardReveal = useReducedMotion() ? { initial: false as const } : productReveal;
  return <section className="products-section" id="products">{(hasText(site.productsHeading) || hasText(site.productsIntro)) && <motion.header {...reveal}>{hasText(site.productsHeading) && <h2>{site.productsHeading}</h2>}{hasText(site.productsIntro) && <p>{site.productsIntro}</p>}</motion.header>}<div className={`product-catalog ${products.length === 2 ? "has-two" : ""}`}>
    {products.map((product, index) => index === 0 ? <motion.a href={`/product/${product.slug}`} data-product-slug={product.slug} onClick={event => onOpen?.(event, product)} className="product-feature" key={product.id} {...cardReveal}><Glass variant="hero" interactive className="product-glass"><div className="product-copy"><span>{String(index + 1).padStart(2,"0")}{hasText(product.tagline) && <> / {product.tagline}</>}</span><div><h3 className="product-name"><ProductIcon url={product.iconUrl}/><span>{product.name}</span></h3>{hasText(product.summary) && <p>{product.summary}</p>}</div>{hasText(site.productActionLabel) && <b>{site.productActionLabel} <KineticArrow size={17} /></b>}</div><ProductVisual product={product} /></Glass></motion.a> : <motion.a href={`/product/${product.slug}`} data-product-slug={product.slug} onClick={event => onOpen?.(event, product)} className="product-item" key={product.id} {...cardReveal}><Glass variant="card" interactive className="product-item-glass"><div className="product-item-copy"><span>{String(index + 1).padStart(2,"0")}{hasText(product.tagline) && <> / {product.tagline}</>}</span><h3 className="product-name"><ProductIcon url={product.iconUrl}/><span>{product.name}</span></h3>{hasText(product.summary) && <p>{product.summary}</p>}{hasText(site.productActionLabel) && <b>{site.productActionLabel} <KineticArrow size={16} /></b>}</div><ProductVisual product={product} compact /></Glass></motion.a>)}
  </div>{products.length === 0 && hasText(site.productsEmptyTitle) && <div className="product-empty"><p>{site.productsEmptyTitle}</p></div>}</section>;
}

export function CompanyStory({ site }: { site: SiteContent }) {
  const reveal = useReducedMotion() ? { initial: false as const } : sectionReveal;
  let principles: { title: string; description?: string }[];
  try { const parsed = JSON.parse(site.companyPrinciplesJson || ""); principles = Array.isArray(parsed) ? parsed.filter(item => item?.title) : []; }
  catch { principles = [[site.principleOneTitle, site.principleOneDescription],[site.principleTwoTitle, site.principleTwoDescription],[site.principleThreeTitle, site.principleThreeDescription]].filter(item => item[0]).map(([title, description]) => ({ title: title || "", description })); }
  if (!hasText(site.companyHeading) && !hasText(site.companyDescription) && !principles.length) return null;
  return <section className={`company-story ${principles.length ? "" : "without-principles"}`} id="company"><motion.div className="company-statement" {...reveal}>{hasText(site.companyHeading) && <h2>{site.companyHeading}</h2>}{hasText(site.companyDescription) && <p>{site.companyDescription}</p>}{hasText(site.companyActionLabel) && <div className="company-links"><a href="/about">{site.companyActionLabel} <KineticArrow size={16} /></a></div>}</motion.div>{principles.length ? <div className="company-principles">{principles.map((item, index) => <motion.article key={`${item.title}-${index}`} {...reveal}><h3>{item.title}</h3>{hasText(item.description) && <p>{item.description}</p>}</motion.article>)}</div> : null}</section>;
}

export function Journal({ articles, site }: { articles: Article[]; site: SiteContent }) {
  const reveal = useReducedMotion() ? { initial: false as const } : editorialReveal;
  return <section className="journal" id="journal"><motion.header {...reveal}>{hasText(site.journalHeading) && <h2>{site.journalHeading}</h2>}{hasText(site.journalActionLabel) && <a href="/news">{site.journalActionLabel} <KineticArrow size={17} /></a>}</motion.header>{articles.length ? <div className={`journal-grid ${articles.length === 1 ? "is-single" : ""}`}>{articles.slice(0, 3).map((article) => <motion.a href={`/news/${article.slug}`} className={`journal-card ${article.coverUrl ? "has-cover" : ""}`} key={article.id} {...reveal}>{article.coverUrl && <img src={article.coverUrl} alt="" loading="lazy" decoding="async" />}<span>{article.category}{article.publishedAt || article.updatedAt ? ` · ${String(article.publishedAt || article.updatedAt).slice(0, 10)}` : ""}</span><div><h3>{article.title}</h3>{hasText(article.excerpt) && <p>{article.excerpt}</p>}</div><KineticArrow size={19} /></motion.a>)}</div> : (hasText(site.journalEmptyTitle) || hasText(site.journalEmptyDescription)) && <div className="journal-empty">{hasText(site.journalEmptyTitle) && <span>{site.journalEmptyTitle}</span>}{hasText(site.journalEmptyDescription) && <p>{site.journalEmptyDescription}</p>}</div>}</section>;
}

export function SiteFooter({ site, products }: { site: SiteContent; products: Product[] }) {
  const email = site.email?.trim();
  const links = parseSiteLinks(site.footerLinksJson);
  const uniqueProducts = products.filter((product, index) => products.findIndex(item => item.slug === product.slug) === index);
  const footerProducts = uniqueProducts.slice(0, 5);
  return <footer className="footer" id="contact"><div className="footer-inner">
    {(hasText(site.contactHeading) || hasText(site.contactDescription) || email) && <div className="footer-lead"><div>{hasText(site.contactHeading) && <h2>{site.contactHeading}</h2>}{hasText(site.contactDescription) && <p>{site.contactDescription}</p>}</div>{email && hasText(site.contactActionLabel) && <a className="footer-mail" href={`mailto:${email}`}>{site.contactActionLabel} <KineticArrow direction="up-right" size={20} /></a>}</div>}
    <div className="footer-main"><div className="footer-brand">{hasText(site.logoUrl) && <b><img src={site.logoUrl} alt="" /></b>}<h3>{site.brandName || site.name}</h3></div><nav className="footer-nav" aria-label="页脚导航">{footerProducts.length > 0 && <div>{hasText(site.footerProductsHeading) && <span>{site.footerProductsHeading}</span>}{footerProducts.map(product => <a href={`/product/${product.slug}`} key={product.slug}>{product.name}</a>)}{uniqueProducts.length > footerProducts.length && hasText(site.footerAllProductsLabel) && <a href="/product">{site.footerAllProductsLabel}</a>}</div>}{links.length > 0 && <div>{hasText(site.footerLinksHeading) && <span>{site.footerLinksHeading}</span>}{links.map((link,index) => <a href={link.url} key={index}>{link.label}</a>)}</div>}{(email || hasText(site.icpNumber)) && <div>{hasText(site.footerContactHeading) && <span>{site.footerContactHeading}</span>}{email && <a href={`mailto:${email}`}>{email}</a>}{hasText(site.icpNumber) && <a href="https://beian.miit.gov.cn" target="_blank" rel="noopener noreferrer">{site.icpNumber}</a>}</div>}</nav></div>
    {(hasText(site.footerCopyright) || hasText(site.footerSignature)) && <div className="footer-bottom">{hasText(site.footerCopyright) && <small>{site.footerCopyright}</small>}{hasText(site.footerSignature) && <span>{site.footerSignature}</span>}</div>}
  </div></footer>;
}

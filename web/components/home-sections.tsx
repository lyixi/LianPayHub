"use client";

import type { MouseEvent } from "react";
import { Glass } from "./glass";
import { ProductIcon, useProductTint } from "./product-icon";
import { KineticArrow } from "./kinetic-arrow";
import { getProductCoverUrl, hasText, parseSiteLinks, type Article, type Product, type SiteContent } from "@/lib/site-api";

function ProductVisual({ product, compact = false }: { product: Product; compact?: boolean }) {
  const media = getProductCoverUrl(product);
  return <div data-product-name={product.name} className={`product-visual ${media ? "has-product-media" : "visual-generic"} ${compact ? "is-compact" : ""}`}>
    {media ? <img src={media} loading="lazy" decoding="async" alt={`${product.name} 产品封面`} /> : <div className="product-generic"><strong>{product.name}</strong></div>}
  </div>;
}

type CatalogProps = { site: SiteContent; onOpen?: (event: MouseEvent<HTMLAnchorElement>, product: Product) => void };

function ProductCard({ product, featured, site, onOpen }: CatalogProps & { product: Product; featured: boolean }) {
  const tint = useProductTint(product);
  return (
    <a href={`/product/${product.slug}`} data-product-slug={product.slug} {...tint.surface}
      onClick={event => onOpen?.(event, product)}
      className={featured ? "product-feature" : "product-item"}>
      <Glass variant={featured ? "hero" : "card"} interactive className={featured ? "product-glass" : "product-item-glass"}>
        <div className={featured ? "product-copy" : "product-item-copy"}>
          {hasText(product.tagline) && <span>{product.tagline}</span>}
          <div className="product-description">
            <h3 className="product-name"><ProductIcon url={tint.url} onReady={tint.onReady} /><span>{product.name}</span></h3>
            {hasText(product.summary) && <p>{product.summary}</p>}
          </div>
          {hasText(site.productActionLabel) && <b>{site.productActionLabel} <KineticArrow size={17} /></b>}
        </div>
        <ProductVisual product={product} compact={!featured} />
      </Glass>
    </a>
  );
}

export function ProductBento({ products, site, onOpen }: CatalogProps & { products: Product[] }) {
  return (
    <section className="products-section" id="products">
      {(hasText(site.productsHeading) || hasText(site.productsIntro)) && <header>
        {hasText(site.productsHeading) && <h2 data-page-title>{site.productsHeading}</h2>}
        {hasText(site.productsIntro) && <p>{site.productsIntro}</p>}
      </header>}
      <div className={`product-catalog${products.length === 2 ? " has-two" : ""}`}>
        {products.map((product, index) => (
          <ProductCard key={product.id} product={product} featured={index === 0} site={site} onOpen={onOpen} />
        ))}
      </div>
      {products.length === 0 && hasText(site.productsEmptyTitle) && <div className="product-empty"><p>{site.productsEmptyTitle}</p></div>}
    </section>
  );
}

export function CompanyStory({ site }: { site: SiteContent }) {
  let principles: { title: string; description?: string }[];
  try { const parsed = JSON.parse(site.companyPrinciplesJson || ""); principles = Array.isArray(parsed) ? parsed.filter(item => item?.title) : []; }
  catch { principles = [[site.principleOneTitle, site.principleOneDescription],[site.principleTwoTitle, site.principleTwoDescription],[site.principleThreeTitle, site.principleThreeDescription]].filter(item => item[0]).map(([title, description]) => ({ title: title || "", description })); }
  if (!hasText(site.companyHeading) && !hasText(site.companyDescription) && !principles.length) return null;
  return <section className={`company-story ${principles.length ? "" : "without-principles"}`} id="company"><div className="company-statement">{hasText(site.companyHeading) && <h2>{site.companyHeading}</h2>}{hasText(site.companyDescription) && <p>{site.companyDescription}</p>}{hasText(site.companyActionLabel) && <div className="company-links"><a href="/about">{site.companyActionLabel} <KineticArrow size={16} /></a></div>}</div>{principles.length ? <div className="company-principles">{principles.map((item, index) => <article key={`${item.title}-${index}`}><h3>{item.title}</h3>{hasText(item.description) && <p>{item.description}</p>}</article>)}</div> : null}</section>;
}

export function Journal({ articles, site }: { articles: Article[]; site: SiteContent }) {
  return (
    <section className="journal" id="journal">
      {(hasText(site.journalHeading) || hasText(site.journalActionLabel)) && <header>
        {hasText(site.journalHeading) && <h2>{site.journalHeading}</h2>}
        {hasText(site.journalActionLabel) && <a href="/news">{site.journalActionLabel} <KineticArrow size={17} /></a>}
      </header>}
      {articles.length > 0 ? (
        <div className="journal-grid">
          {articles.slice(0, 3).map(article => {
            const date = String(article.publishedAt || article.updatedAt || "").slice(0, 10);
            return (
              <a href={`/news/${article.slug}`} className="journal-card" key={article.id}>
                {article.coverUrl && <div className="journal-cover"><img src={article.coverUrl} alt="" loading="lazy" decoding="async" /></div>}
                <div className="journal-copy">
                  {(hasText(article.category) || date) && <div className="journal-meta">
                    {hasText(article.category) && <span>{article.category}</span>}
                    {date && <time dateTime={date}>{date}</time>}
                  </div>}
                  <h3>{article.title}</h3>
                  {hasText(article.excerpt) && <p>{article.excerpt}</p>}
                </div>
                <KineticArrow size={21} />
              </a>
            );
          })}
        </div>
      ) : (hasText(site.journalEmptyTitle) || hasText(site.journalEmptyDescription)) && (
        <div className="journal-empty">
          {hasText(site.journalEmptyTitle) && <span>{site.journalEmptyTitle}</span>}
          {hasText(site.journalEmptyDescription) && <p>{site.journalEmptyDescription}</p>}
        </div>
      )}
    </section>
  );
}

export function SiteFooter({ site, products }: { site: SiteContent; products: Product[] }) {
  const email = site.email?.trim();
  const links = parseSiteLinks(site.footerLinksJson);
  const uniqueProducts = products.filter((product, index) => products.findIndex(item => item.slug === product.slug) === index);
  const footerProducts = uniqueProducts.slice(0, 5);
  return <footer className="footer" id="contact"><div className="footer-inner">
    {(hasText(site.contactHeading) || hasText(site.contactDescription) || email) && <div className="footer-lead"><div>{hasText(site.contactHeading) && <h2>{site.contactHeading}</h2>}{hasText(site.contactDescription) && <p>{site.contactDescription}</p>}</div>{email && hasText(site.contactActionLabel) && <a className="footer-mail" href={`mailto:${email}`}>{site.contactActionLabel} <KineticArrow direction="up-right" size={20} /></a>}</div>}
    <div className="footer-main"><div className={`footer-brand${hasText(site.logoUrl) ? " has-logo" : ""}`}>{hasText(site.logoUrl) && <b><img src={site.logoUrl} alt="" /></b>}<h3>{site.brandName || site.name}</h3></div><nav className="footer-nav" aria-label="页脚导航">{footerProducts.length > 0 && <div>{hasText(site.footerProductsHeading) && <span>{site.footerProductsHeading}</span>}{footerProducts.map(product => <a href={`/product/${product.slug}`} key={product.slug}>{product.name}</a>)}{uniqueProducts.length > footerProducts.length && hasText(site.footerAllProductsLabel) && <a href="/product">{site.footerAllProductsLabel}</a>}</div>}{links.length > 0 && <div>{hasText(site.footerLinksHeading) && <span>{site.footerLinksHeading}</span>}{links.map((link,index) => <a href={link.url} key={index}>{link.label}</a>)}</div>}{(email || hasText(site.icpNumber)) && <div>{hasText(site.footerContactHeading) && <span>{site.footerContactHeading}</span>}{email && <a href={`mailto:${email}`}>{email}</a>}{hasText(site.icpNumber) && <a href="https://beian.miit.gov.cn" target="_blank" rel="noopener noreferrer">{site.icpNumber}</a>}</div>}</nav></div>
    {(hasText(site.footerCopyright) || hasText(site.footerSignature)) && <div className="footer-bottom">{hasText(site.footerCopyright) && <small>{site.footerCopyright}</small>}{hasText(site.footerSignature) && <span>{site.footerSignature}</span>}</div>}
  </div></footer>;
}

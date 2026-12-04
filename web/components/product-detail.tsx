"use client";

import { ExternalLink, Sparkles } from "lucide-react";
import { useEffect, useMemo, useState } from "react";
import { Glass } from "./glass";
import { getProductCoverUrl, safeProductActionUrl, hasText, hasRichContent, type Product, type ProductAsset, type SiteContent } from "@/lib/site-api";
import { SiteFooter } from "./home-sections";
import { RichTextContent } from "./rich-text-content";
import { ProductIcon } from "./product-icon";
import { KineticArrow } from "./kinetic-arrow";

export function ProductDetail({ product, site, products }: { product: Product; site: SiteContent; products: Product[] }) {
  const assets = useMemo<ProductAsset[]>(() => { try { const parsed = JSON.parse(product.mediaJson || "[]"); return Array.isArray(parsed) ? parsed : []; } catch { return []; } }, [product.mediaJson]);
  const cover = getProductCoverUrl(product);
  const slides: ProductAsset[] = cover ? [
    assets.find(asset => asset?.url === cover) || { id: 0, url: cover, title: product.name },
    ...assets.filter(asset => asset?.url && asset.url !== cover),
  ] : assets.filter(asset => asset?.url);
  const actions = (product.actions || []).filter(action => safeProductActionUrl(action.url));
  const [active, setActive] = useState(0);
  useEffect(() => setActive(0), [product.id]);
  const current = slides[active] || slides[0];
  const storyContent = product.content?.trim();

  return <><main className="product-page">
    <section className="product-hero"><h1 className="product-name"><ProductIcon url={product.iconUrl}/><span>{product.name}</span></h1>{hasText(product.tagline) && <p>{product.tagline}</p>}</section>
    <section className="detail-visual"><Glass variant="hero" liquid className="detail-visual-glass"><div className="detail-media-stage">{current ? <img src={current.url} alt={current.altText || current.title || product.name}/> : <div className="detail-app"><aside><b>{product.name.slice(0, 1)}</b><i /><i /><i /></aside><article><small>{product.name}</small>{hasText(product.tagline) && <h2>{product.tagline}</h2>}{hasText(product.summary) && <p>{product.summary}</p>}<div className="detail-line" /></article>{hasText(product.summary) && <div className="detail-assist"><Sparkles size={18} /><b>产品亮点</b><p>{product.summary}</p></div>}</div>}</div>{slides.length > 1 && <div className="detail-gallery"><button type="button" className="detail-gallery-arrow" onClick={() => setActive((active - 1 + slides.length) % slides.length)} aria-label="上一张"><KineticArrow direction="left" size={17} /></button><div className="detail-gallery-thumbs">{slides.map((slide, index) => <button type="button" className={index === active ? "is-active" : ""} key={`${slide.id}-${slide.url}`} onClick={() => setActive(index)}><img src={slide.url} alt=""/></button>)}</div><button type="button" className="detail-gallery-arrow" onClick={() => setActive((active + 1) % slides.length)} aria-label="下一张"><KineticArrow size={17} /></button></div>}</Glass>{actions.length > 0 && <div className="detail-actions">{actions.map((action,index) => <Glass variant="control" interactive key={`${index}-${action.url}`}><a href={action.url} target="_blank" rel="noopener noreferrer">{action.label} <ExternalLink size={16}/></a></Glass>)}</div>}</section>
    {hasRichContent(storyContent) && <section className="product-story"><RichTextContent content={storyContent}/></section>}
  </main><SiteFooter site={site} products={products} /></>;
}

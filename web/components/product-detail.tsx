"use client";

import { Download, ExternalLink, Sparkles } from "lucide-react";
import { useEffect, useMemo, useRef, useState } from "react";
import { Glass } from "./glass";
import { getProductCoverUrl, safeProductActionUrl, hasText, hasRichContent, type Product, type ProductAsset, type SiteContent } from "@/lib/site-api";
import { SiteFooter } from "./home-sections";
import { RichTextContent } from "./rich-text-content";
import { ProductIcon } from "./product-icon";
import { KineticArrow } from "./kinetic-arrow";

export function ProductDetail({ product, site, products }: { product: Product; site: SiteContent; products: Product[] }) {
  const cover = getProductCoverUrl(product);
  const slides = useMemo<ProductAsset[]>(() => {
    let assets: ProductAsset[] = [];
    try {
      const parsed = JSON.parse(product.mediaJson || "[]");
      if (Array.isArray(parsed)) assets = parsed.filter(asset => asset?.url);
    } catch { /* The cover can still be shown without gallery data. */ }
    return cover ? [
      assets.find(asset => asset.url === cover) || { id: 0, url: cover, title: product.name },
      ...assets.filter(asset => asset.url !== cover),
    ] : assets;
  }, [cover, product.mediaJson, product.name]);

  const actions = (product.actions || []).filter(action => safeProductActionUrl(action.url));
  const storyContent = product.content?.trim();
  const stage = useRef<HTMLDivElement>(null);
  const thumbnails = useRef<HTMLDivElement>(null);
  const requestVersion = useRef(0);
  const [requested, setRequested] = useState<number | null>(null);
  const [frame, setFrame] = useState<{ index: number; previous: number | null }>({ index: 0, previous: null });
  const [failed, setFailed] = useState(false);
  const imageOrder = [...new Set([frame.index, frame.previous, requested])].filter(index => index !== null);

  useEffect(() => {
    if (requested === null) return;
    const image = stage.current?.querySelector<HTMLImageElement>(`[data-gallery-index="${requested}"]`);
    if (!image) return;

    let active = true;
    const version = requestVersion.current;
    void image.decode().then(() => {
      if (!active || version !== requestVersion.current) return;
      const reduce = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
      setFrame({ index: requested, previous: reduce ? null : frame.index });
      setRequested(null);
    }, () => {
      if (!active || version !== requestVersion.current) return;
      setFailed(true);
      setRequested(null);
    });

    return () => { active = false; };
  }, [requested, frame.index]);

  useEffect(() => {
    const strip = thumbnails.current;
    const selected = strip?.querySelector('[aria-current="true"]');
    if (!strip || !selected) return;
    const track = strip.getBoundingClientRect();
    const thumb = selected.getBoundingClientRect();
    const offset = thumb.left < track.left + 2 ? thumb.left - track.left - 2 : Math.max(0, thumb.right - track.right + 2);
    if (!offset) return;
    const reduce = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    strip.scrollBy({ left: offset, behavior: reduce ? "instant" : "smooth" });
  }, [frame.index]);

  function select(index: number) {
    if (index === requested) return;
    requestVersion.current += 1;
    setFailed(false);
    setRequested(index === frame.index ? null : index);
  }

  function step(direction: -1 | 1) {
    select(((requested ?? frame.index) + direction + slides.length) % slides.length);
  }

  return (
    <>
      <main className="product-page">
        <section className="product-hero">
          <h1 className="product-name" data-page-title><ProductIcon url={product.iconUrl} /><span>{product.name}</span></h1>
          {hasText(product.tagline) && <p>{product.tagline}</p>}
        </section>
        <section className="detail-visual">
          <Glass variant="hero" liquid className="detail-visual-glass">
            <div ref={stage} className="detail-media-stage" aria-busy={requested !== null}>
              {slides.length > 0 ? imageOrder.map(index => {
                const slide = slides[index];
                const current = index === frame.index;
                return (
                  <img key={index} data-gallery-index={index}
                    className={current ? `detail-gallery-current${frame.previous === null ? "" : " is-entering"}` : index === frame.previous ? "detail-gallery-previous" : "detail-gallery-pending"}
                    src={slide.url} alt={current ? slide.altText || slide.title || product.name : ""} aria-hidden={!current}
                    onAnimationEnd={event => {
                      if (event.animationName !== "detail-gallery-in") return;
                      setFrame(latest => latest.index === index ? { index, previous: null } : latest);
                    }}
                  />
                );
              }) : (
                <div className="detail-app">
                  <aside><b>{product.name.slice(0, 1)}</b><i /><i /><i /></aside>
                  <article>
                    <small>{product.name}</small>
                    {hasText(product.tagline) && <h2>{product.tagline}</h2>}
                    {hasText(product.summary) && <p>{product.summary}</p>}
                    <div className="detail-line" />
                  </article>
                  {hasText(product.summary) && <div className="detail-assist"><Sparkles size={18} /><b>产品亮点</b><p>{product.summary}</p></div>}
                </div>
              )}
            </div>
            {slides.length > 1 && (
              <div className="detail-gallery">
                <button type="button" className="detail-gallery-arrow" onClick={() => step(-1)} aria-label="上一张"><KineticArrow direction="left" size={17} /></button>
                <div ref={thumbnails} className="detail-gallery-thumbs">
                  {slides.map((slide, index) => (
                    <button type="button" key={`${slide.id}-${slide.url}`} className={index === frame.index ? "is-active" : ""}
                      aria-label={`第 ${index + 1} 张${slide.title ? `，${slide.title}` : ""}`}
                      aria-current={index === frame.index ? "true" : undefined}
                      data-pending={index === requested} onClick={() => select(index)}>
                      <img src={slide.url} alt="" />
                    </button>
                  ))}
                </div>
                <button type="button" className="detail-gallery-arrow" onClick={() => step(1)} aria-label="下一张"><KineticArrow size={17} /></button>
              </div>
            )}
            {failed && <p className="detail-gallery-error" role="status">图片加载失败，请重新选择。</p>}
          </Glass>
          {actions.length > 0 && <div className="detail-actions">{actions.map((action, index) => {
            const Icon = action.type === "DOWNLOAD" ? Download : ExternalLink;
            return <Glass variant="control" interactive key={`${index}-${action.url}`}>
              <a href={action.url} target="_blank" rel="noopener noreferrer">{action.label} <Icon aria-hidden="true" className={action.type === "DOWNLOAD" ? "detail-action-icon is-download" : "detail-action-icon"} size={16} /></a>
            </Glass>;
          })}</div>}
        </section>
        {hasRichContent(storyContent) && <section className="product-story"><RichTextContent content={storyContent} /></section>}
      </main>
      <SiteFooter site={site} products={products} />
    </>
  );
}

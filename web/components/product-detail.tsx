"use client";

import { trackWebsiteEvent } from "@/lib/website-events";
import { Sparkles } from "lucide-react";
import { type CSSProperties, useEffect, useMemo, useRef, useState } from "react";
import { Glass } from "./glass";
import { getProductCoverUrl, safeProductActionUrl, hasText, hasRichContent, type Product, type ProductAction, type ProductAsset, type SiteContent } from "@/lib/site-api";
import { SiteFooter } from "./home-sections";
import { RichTextContent } from "./rich-text-content";
import { ProductIcon, useProductTint } from "./product-icon";
import { KineticArrow } from "./kinetic-arrow";

function ProductActionLink({ productId, action }: { productId: number; action: ProductAction }) {
  const track = () => {
    if (action.actionId) trackWebsiteEvent({ kind: "ACTION", id: productId, actionId: action.actionId });
  };
  const download = action.type === "DOWNLOAD";
  return (
    <a href={action.url} target="_blank" rel="noopener noreferrer"
      onPointerEnter={event => {
        if (event.pointerType === "mouse") event.currentTarget.dataset.motion = "preview";
      }}
      onFocus={event => {
        if (event.currentTarget.matches(":focus-visible")) event.currentTarget.dataset.motion = "preview";
      }}
      onClick={event => { event.currentTarget.dataset.motion = "launch"; if (event.isTrusted) track(); }}
      onAuxClick={event => { if (event.button === 1 && event.isTrusted) track(); }}
      onAnimationEnd={event => {
        if (event.target === event.currentTarget.querySelector(".action-arrow")) delete event.currentTarget.dataset.motion;
      }}>
      {action.label}
      <svg className={`detail-action-icon ${download ? "is-download" : "is-external"}`}
        width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor"
        strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" focusable="false">
        <path className="action-frame" d={download
          ? "M3.5 15v3.5a2 2 0 0 0 2 2h13a2 2 0 0 0 2-2V15"
          : "M10 4.5H6a2.5 2.5 0 0 0-2.5 2.5v11A2.5 2.5 0 0 0 6 20.5h11a2.5 2.5 0 0 0 2.5-2.5v-4"} />
        <path className="action-arrow" d={download
          ? "M12 3v12m-5-5 5 5 5-5"
          : "M10 14 20.5 3.5M13.5 3.5h7v7"} />
      </svg>
    </a>
  );
}

export function ProductDetail({ product, site, products }: { product: Product; site: SiteContent; products: Product[] }) {
  const tint = useProductTint(product);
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
  const thumbnails = useRef<HTMLDivElement>(null);
  const [gallery, setGallery] = useState({
    index: 0, loaded: null as number | null, previous: null as number | null,
    ratio: 16 / 9, failed: false,
  });
  const { index: selected, loaded, previous, ratio, failed } = gallery;
  const loading = !failed && selected !== loaded;
  // Keep the last good image visible while the selected one loads.
  const visible = loaded ?? selected;
  const imageOrder = [loaded, loading ? selected : previous].filter(index => index !== null);

  useEffect(() => {
    const strip = thumbnails.current;
    if (!strip) return;
    const buttons = Array.from(strip.querySelectorAll("button"));
    const active = buttons[selected];
    if (!active) return;
    const reveal = () => {
      const track = strip.getBoundingClientRect();
      const thumb = active.getBoundingClientRect();
      const offset = thumb.left < track.left + 2 ? thumb.left - track.left - 2 : Math.max(0, thumb.right - track.right + 2);
      if (!offset) return;
      const reduce = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
      strip.scrollBy({ left: offset, behavior: reduce ? "instant" : "smooth" });
    };
    // A thumbnail before the selected one can change width as its image arrives.
    const observer = new ResizeObserver(reveal);
    observer.observe(strip);
    buttons.forEach(button => observer.observe(button));
    return () => observer.disconnect();
  }, [selected]);

  function select(target: number | ((index: number) => number)) {
    setGallery(state => {
      const index = typeof target === "number" ? target : target(state.index);
      if (index === state.index && !state.failed) return state;
      return { ...state, index, previous: null, failed: false };
    });
  }

  function loadedImage(index: number, image: HTMLImageElement) {
    const ratio = image.naturalWidth / image.naturalHeight;
    const reduce = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    setGallery(state => {
      if (index !== state.index || state.loaded === index) return state;
      return { ...state, loaded: index, previous: reduce ? null : state.loaded, ratio };
    });
  }

  function step(direction: -1 | 1, button: HTMLButtonElement) {
    // Keep quick taps and keyboard activation visible after :active ends.
    button.animate(
      { backgroundColor: ["var(--gallery-press)", "var(--glass-fill)"] },
      { duration: 320, easing: "cubic-bezier(.25,.1,.25,1)" },
    );
    select(index => (index + direction + slides.length) % slides.length);
  }

  return (
    <>
      <main className="product-page" {...tint.surface}>
        <section className="product-hero">
          <h1 className="product-name" data-page-title><ProductIcon url={tint.url} onReady={tint.onReady} /><span>{product.name}</span></h1>
          {hasText(product.tagline) && <p>{product.tagline}</p>}
        </section>
        <section className="detail-visual">
          {slides.length > 0 ? <div className="detail-image-gallery">
            <div className="detail-gallery-stage" aria-busy={loading}
              style={{ "--gallery-ratio": ratio } as CSSProperties}>
              {imageOrder.map(index => {
                const slide = slides[index];
                const current = index === visible;
                return (
                  <img key={index} data-gallery-index={index}
                    className={current ? `detail-gallery-current${previous === null ? "" : " is-entering"}` : index === previous ? "detail-gallery-previous" : "detail-gallery-pending"}
                    src={slide.url} alt={current ? slide.altText || slide.title || product.name : ""} aria-hidden={!current}
                    fetchPriority={index === selected ? "high" : "low"}
                    ref={image => {
                      // Re-selecting the outgoing image during a fade reuses its already loaded element.
                      if (index === selected && loading && image?.complete && image.naturalWidth) loadedImage(index, image);
                    }}
                    onLoad={event => loadedImage(index, event.currentTarget)}
                    onError={() => setGallery(state => state.index === index ? { ...state, failed: true, previous: null } : state)}
                    onAnimationEnd={event => {
                      if (event.animationName === "detail-gallery-in") {
                        setGallery(state => state.index === index ? { ...state, previous: null } : state);
                      }
                    }}
                  />
                );
              })}
            </div>
            {slides.length > 1 && (
              <div className="detail-gallery">
                <button type="button" className="detail-gallery-arrow" onClick={event => step(-1, event.currentTarget)} aria-label="上一张"><KineticArrow direction="left" size={17} /></button>
                <div ref={thumbnails} className="detail-gallery-thumbs">
                  {slides.map((slide, index) => (
                    <button type="button" key={`${slide.id}-${slide.url}`} className={index === selected ? "is-active" : ""}
                      aria-label={`第 ${index + 1} 张${slide.title ? `，${slide.title}` : ""}`}
                      aria-current={index === selected ? "true" : undefined}
                      data-number={index + 1} onClick={() => select(index)}>
                      <img src={slide.url} alt="" loading="lazy" fetchPriority="low"
                        onLoad={event => { event.currentTarget.dataset.ready = "true"; }} />
                    </button>
                  ))}
                </div>
                <button type="button" className="detail-gallery-arrow" onClick={event => step(1, event.currentTarget)} aria-label="下一张"><KineticArrow size={17} /></button>
              </div>
            )}
            {failed && <p className="detail-gallery-error" role="status">图片加载失败，请重新选择。</p>}
          </div> : (
            <Glass variant="hero" liquid className="detail-visual-glass">
              <div className="detail-media-stage">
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
              </div>
            </Glass>
          )}
          {actions.length > 0 && <div className="detail-actions">{actions.map((action, index) => (
            <Glass variant="control" interactive key={`${index}-${action.url}`}>
              <ProductActionLink productId={product.id} action={action} />
            </Glass>
          ))}</div>}
        </section>
        {hasRichContent(storyContent) && <section className="product-story"><RichTextContent content={storyContent} /></section>}
      </main>
      <SiteFooter site={site} products={products} />
    </>
  );
}

"use client";

import { useEffect, useRef, useState, type MouseEvent } from "react";
import { KineticArrow } from "./kinetic-arrow";
import { ProductIcon, productIconUrl } from "./product-icon";
import { FEATURED_PRODUCT_DISABLED, getProductCoverUrl, hasText, type Product, type SiteContent } from "@/lib/site-api";

export type HeroContent = SiteContent;
export type HeroSlide = { type?: "product" | "article" | "custom"; display?: "card" | "banner" | "tag"; title: string; eyebrow?: string; description?: string; imageUrl?: string; href?: string };

export function HeroSection({ content, slides = [], products = [], onOpen }: { content: HeroContent; slides?: HeroSlide[]; products?: Product[]; onOpen?: (event: MouseEvent<HTMLAnchorElement>, product: Product) => void }) {
  const featured = content.featuredProductSlug === FEATURED_PRODUCT_DISABLED
    ? undefined
    : products.find(product => product.slug === content.featuredProductSlug) ?? products[0];
  const [activeSlide, setActiveSlide] = useState(0);
  const [outgoingSlide, setOutgoingSlide] = useState<number | null>(null);
  const [reducedMotion, setReducedMotion] = useState(false);
  const [pageLoaded, setPageLoaded] = useState(false);
  const transitionTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const slide = slides[activeSlide % Math.max(slides.length, 1)];
  const previousSlide = outgoingSlide === null ? undefined : slides[outgoingSlide % Math.max(slides.length, 1)];
  const title = slide ? slide.title : featured?.name;
  const description = slide ? slide.description : featured?.tagline;
  const href = slide?.href || (featured ? `/product/${featured.slug}` : "/#products");
  const image = slide ? slide.imageUrl : featured && getProductCoverUrl(featured);
  const coverImage = useRef<HTMLImageElement>(null);
  const [entrance, setEntrance] = useState<"waiting" | "playing" | "static">(
    () => hasText(image) ? "waiting" : "static",
  );
  const featuredProduct = slide ? products.find(product => slide.href === `/product/${product.slug}`) : featured;

  useEffect(() => {
    const markLoaded = () => setPageLoaded(true);
    if (document.readyState === "complete") markLoaded();
    else window.addEventListener("load", markLoaded, { once: true });
    return () => window.removeEventListener("load", markLoaded);
  }, []);

  useEffect(() => {
    const query = window.matchMedia("(prefers-reduced-motion: reduce)");
    const update = () => {
      setReducedMotion(query.matches);
      if (query.matches) setEntrance("static");
    };
    update();
    query.addEventListener("change", update);
    return () => {
      query.removeEventListener("change", update);
      if (transitionTimer.current) clearTimeout(transitionTimer.current);
    };
  }, []);

  useEffect(() => {
    if (entrance !== "waiting") return;
    const cover = coverImage.current;
    if (!cover) return;

    let active = true;
    let reveal: number | undefined;
    const introEnd = performance.now() + 420;
    const finish = (next: "playing" | "static") => {
      if (active) setEntrance(current => current === "waiting" ? next : current);
    };
    const timeout = window.setTimeout(() => finish("static"), 1800);
    void cover.decode().then(() => {
      if (!active) return;
      reveal = window.setTimeout(() => finish("playing"), Math.max(0, introEnd - performance.now()));
    }, () => finish("static"));

    return () => {
      active = false;
      window.clearTimeout(timeout);
      window.clearTimeout(reveal);
    };
  }, [entrance]);

  const showNextSlide = () => {
    if (slides.length < 2) return;
    const next = (activeSlide + 1) % slides.length;
    if (transitionTimer.current) clearTimeout(transitionTimer.current);
    if (reducedMotion) {
      setOutgoingSlide(null);
      setActiveSlide(next);
      return;
    }
    setOutgoingSlide(activeSlide);
    setActiveSlide(next);
    transitionTimer.current = setTimeout(() => {
      setOutgoingSlide(null);
      transitionTimer.current = null;
    }, 760);
  };

  return <section className="showcase-hero" id="top">
    <div className="showcase-hero-inner">
      <div className="showcase-intro">
        <h1>{content.brandName || content.name}<span className="showcase-period" data-loaded={pageLoaded}>。</span></h1>
        <div className="showcase-intro-bottom">{(hasText(content.heroTitle) || hasText(content.heroDescription)) && <p>{hasText(content.heroTitle) && <strong>{content.heroTitle}</strong>}{hasText(content.heroDescription) && <span>{content.heroDescription}</span>}</p>}<a href="#products" className="showcase-round-link" aria-label="查看产品"><KineticArrow direction="down" size={23} /></a></div>
      </div>
      {(slide || featured) && <div className={`showcase-feature ${image ? "has-feature-image" : ""}`} id="preview"
        data-entrance={entrance} onFocus={() => setEntrance("static")}>
        <div className={`showcase-feature-art ${image ? "has-image" : ""}${outgoingSlide !== null ? " is-transitioning" : ""}`}>
          {previousSlide?.imageUrl && <img className="showcase-feature-image is-outgoing" src={previousSlide.imageUrl} alt="" aria-hidden="true" />}
          {image ? <img key={activeSlide} ref={coverImage} fetchPriority={activeSlide === 0 ? "high" : "auto"} className={outgoingSlide !== null ? "showcase-feature-image is-incoming" : "showcase-feature-image"} src={image} alt={`${title} 产品展示`} /> : <div key={activeSlide} className={`showcase-slide-poster${outgoingSlide !== null ? " is-incoming" : ""}`}>{hasText(slide?.eyebrow) && <span>{slide?.eyebrow}</span>}</div>}
        </div>
        <div className={`showcase-feature-copy${outgoingSlide !== null ? " is-transitioning" : ""}`}><h2 className="product-name" key={`title-${activeSlide}`}><ProductIcon url={productIconUrl(featuredProduct)}/><span>{title}</span></h2>{hasText(description) && <p key={`description-${activeSlide}`}>{description}</p>}{hasText(content.heroActionLabel) && <a href={href} onClick={event => { if (featuredProduct && href === `/product/${featuredProduct.slug}`) onOpen?.(event, featuredProduct); }}>{content.heroActionLabel} <KineticArrow direction="up-right" size={19} /></a>}</div>
        <div className={`showcase-feature-index${slides.length > 1 ? " is-carousel" : ""}`}><span>{String(slides.length > 1 ? activeSlide + 1 : 1).padStart(2, "0")} / {String(slides.length > 1 ? slides.length : 1).padStart(2, "0")}</span>{slides.length > 1 ? <button type="button" title="下一张" aria-label="下一张" onClick={showNextSlide}><KineticArrow size={20} /></button> : <a href="#products" aria-label="浏览全部产品"><KineticArrow size={20} /></a>}</div>
      </div>}
    </div>
  </section>;
}

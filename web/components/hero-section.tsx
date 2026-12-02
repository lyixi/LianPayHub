"use client";

import { ArrowDown, ArrowRight, ArrowUpRight } from "lucide-react";
import { useState } from "react";
import { ProductIcon } from "./product-icon";
import { getProductCoverUrl, type Product } from "@/lib/site-api";

export type HeroContent = { name: string; heroTitle: string; heroDescription: string; heroLocation: string; heroEyebrow?: string };
export type HeroSlide = { type?: "product" | "article" | "custom"; display?: "card" | "banner" | "tag"; title: string; eyebrow?: string; description?: string; imageUrl?: string; href?: string };

export function HeroSection({ content, slides = [], products = [] }: { content: HeroContent; slides?: HeroSlide[]; products?: Product[] }) {
  const featured = products[0];
  const [activeSlide, setActiveSlide] = useState(0);
  const slide = slides[activeSlide % Math.max(slides.length, 1)];
  const title = slide?.title || featured?.name || "持续构建有用的产品";
  const description = slide?.description || featured?.tagline || "围绕真实需求，持续打磨软件体验。";
  const href = slide?.href || (featured ? `/product/${featured.slug}` : "/#products");
  const image = slide ? slide.imageUrl : featured && getProductCoverUrl(featured);
  const featuredProduct = slide ? products.find(product => slide.href === `/product/${product.slug}`) : featured;

  return <section className="showcase-hero" id="top">
    <div className="showcase-hero-inner">
      <div className="showcase-intro">
        <h1>懒一夕<span>。</span></h1>
        <div className="showcase-intro-bottom"><p><strong>让想法拥有更好的工具。</strong><span>{content.heroDescription || "为创作、直播与高效工作打造更自然的软件工具。"}</span></p><a href="#products" className="showcase-round-link" aria-label="查看产品"><ArrowDown size={23} /></a></div>
      </div>
      <div className={`showcase-feature ${image ? "has-feature-image" : ""}`} id="preview">
        <div className={`showcase-feature-art ${image ? "has-image" : ""}`}>
          {image ? <img src={image} alt={`${title} 产品展示`} /> : slide || !featured || featured.slug !== "writing-world" ? <div className="showcase-slide-poster"><span>{slide?.eyebrow || "懒一夕"}</span><strong>{title}</strong></div> : <div className="showcase-editor" aria-label="写作工具界面示意"><div className="showcase-editor-top"><span>写作天下</span><span>创作工作区</span><span>● ● ●</span></div><div className="showcase-editor-body"><aside><span>作品</span><b>北境来信</b><small>卷一 · 风从海上来</small><i>没有寄出的信</i><i>旧站台</i><i>漫长的回声</i></aside><article><small>CHAPTER 01</small><h2>没有寄出的信</h2><p>雨是在傍晚停的。<br />积水沿着屋檐落下，<br />像一段迟迟不肯结束的省略号。</p><div className="showcase-editor-caret" /></article></div></div>}
        </div>
        <div className="showcase-feature-copy"><h2 className="product-name"><ProductIcon url={featuredProduct?.iconUrl}/><span>{title}</span></h2><p>{description}</p><a href={href}>走近这款产品 <ArrowUpRight size={19} /></a></div>
        <div className="showcase-feature-index"><span>{String(slides.length ? activeSlide + 1 : 1).padStart(2, "0")} / {String(Math.max(slides.length, products.length, 1)).padStart(2, "0")}</span>{slides.length > 1 ? <button type="button" title="下一张" aria-label="下一张" onClick={() => setActiveSlide((activeSlide + 1) % slides.length)}><ArrowRight size={20} /></button> : <a href="#products" aria-label="浏览全部产品"><ArrowRight size={20} /></a>}</div>
      </div>
    </div>
  </section>;
}

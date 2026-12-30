"use client";

import { useEffect, useRef, useState, type MouseEvent } from "react";
import { useWebsiteView } from "@/lib/website-events";
import { flushSync } from "react-dom";
import dynamic from "next/dynamic";
import { HeroSection, type HeroSlide } from "@/components/hero-section";
import { CompanyStory, Journal, ProductBento, SiteFooter } from "@/components/home-sections";
import { SiteHeader } from "@/components/site-header";
import { ProductDetail } from "@/components/product-detail";
import { KineticArrow } from "@/components/kinetic-arrow";
import { api, getProductCoverUrl, hasText, type Article, type ContentPage, type Product, type SiteContent } from "@/lib/site-api";

const RichTextContent = dynamic(() => import("@/components/rich-text-content").then(module => module.RichTextContent));

const defaultSite = { name: "", heroTitle: "", heroDescription: "", heroLocation: "" } as SiteContent;
const fallbackProducts: Product[] = [];
const fallbackArticles: Article[] = [];

function ArticleView({ article, site, products }: { article: Article; site: SiteContent; products: Product[] }) {
  return <><main className="article-page"><a href="/news" className="back-link"><KineticArrow direction="left" size={16} /> 返回全部动态</a><header><span>{article.category}</span><h1 data-page-title>{article.title}</h1>{hasText(article.excerpt) && <p>{article.excerpt}</p>}<small>{String(article.publishedAt || article.updatedAt || "").slice(0, 10)}</small></header><RichTextContent content={article.content}/></main><SiteFooter site={site} products={products} /></>;
}

function NewsDirectory({ articles, site, products }: { articles: Article[]; site: SiteContent; products: Product[] }) {
  return <><main className={`news-page ${articles.length === 1 ? "is-single" : ""}`}><a href="/" className="back-link"><KineticArrow direction="left" size={16} /> 返回首页</a>{(hasText(site.newsHeading) || hasText(site.newsIntro)) && <header>{hasText(site.newsHeading) && <h1 data-page-title>{site.newsHeading}</h1>}{hasText(site.newsIntro) && <p>{site.newsIntro}</p>}</header>}<div>{articles.map(article => <a href={`/news/${article.slug}`} key={article.id}><span>{article.category}</span><h2>{article.title}</h2>{hasText(article.excerpt) && <p>{article.excerpt}</p>}<KineticArrow size={20} /></a>)}</div></main><SiteFooter site={site} products={products} /></>;
}

function PageView({ page, site, products }: { page: ContentPage; site: SiteContent; products: Product[] }) {
  return <><main className="content-page"><a href="/" className="back-link"><KineticArrow direction="left" size={16} /> 返回首页</a><header><h1 data-page-title>{page.title}</h1>{hasText(page.excerpt) && <p>{page.excerpt}</p>}</header>{page.coverUrl && <figure><img src={page.coverUrl} alt={page.title}/></figure>}<RichTextContent content={page.content}/></main><SiteFooter site={site} products={products}/></>;
}

function RouteFailure({ site }: { site: SiteContent }) {
  return <><main className="content-page content-failure"><a href="/" className="back-link"><KineticArrow direction="left" size={16} /> 返回首页</a><header><h1>内容暂时无法打开。</h1><p>请检查网络后重试，或先浏览其他内容。</p></header><div className="content-failure-actions"><button type="button" onClick={() => location.reload()}>重新加载</button><a href="/#products">浏览产品</a></div></main><SiteFooter site={site} products={fallbackProducts}/></>;
}

// A shared image leaves its clipping card during the transition. Only corners
// touching the card edge should be rounded (top, bottom or side by layout).
function cardImageCorners(visual: HTMLElement) {
  const card = visual.closest<HTMLElement>(".product-glass, .product-item-glass");
  if (!card) return getComputedStyle(visual).borderRadius;
  const bounds = card.getBoundingClientRect();
  const image = visual.getBoundingClientRect();
  const style = getComputedStyle(card);
  const left = image.left - bounds.left <= card.clientLeft + 1;
  const right = bounds.right - image.right <= card.clientLeft + 1;
  const top = image.top - bounds.top <= card.clientTop + 1;
  const bottom = bounds.bottom - image.bottom <= card.clientTop + 1;
  const radius = (touches: boolean, value: string) =>
    touches ? Math.max(0, parseFloat(value) - card.clientTop) + "px" : "0px";
  return [
    radius(top && left, style.borderTopLeftRadius), radius(top && right, style.borderTopRightRadius),
    radius(bottom && right, style.borderBottomRightRadius), radius(bottom && left, style.borderBottomLeftRadius),
  ].join(" ");
}

export default function Home() {
  const [site, setSite] = useState(defaultSite);
  const [products, setProducts] = useState<Product[]>(fallbackProducts);
  const [articles, setArticles] = useState<Article[]>(fallbackArticles);
  const [pages, setPages] = useState<ContentPage[]>([]);
  const [ready, setReady] = useState(false);
  const [routeFailed, setRouteFailed] = useState(false);
  const [pathname, setPathname] = useState("");
  const transitionActive = useRef(false);
  const [routeTransitioning, setRouteTransitioning] = useState(false);
  const path = pathname.split("/").filter(Boolean);
  const changeProductRoute = (nextPath: string, source?: HTMLAnchorElement, scrollPosition = 0) => {
    if (transitionActive.current) { flushSync(() => setPathname(nextPath)); window.scrollTo({ top: scrollPosition, behavior: "instant" }); return; }
    const movingToProduct = nextPath.startsWith("/product/");
    const reduced = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    const transition = !reduced && document.startViewTransition;
    const root = document.documentElement;
    const named: HTMLElement[] = [];
    const name = (element: Element | null, value: string) => {
      if (element instanceof HTMLElement) { element.style.viewTransitionName = value; named.push(element); }
    };
    const product = products.find(item => `/product/${item.slug}` === (movingToProduct ? nextPath : pathname));
    const cover = product && getProductCoverUrl(product);
    const capture = (detail: boolean, phase: "from" | "to") => {
      if (!product) return;
      if (phase === "to" && !root.style.getPropertyValue("--product-corners-from") && detail) return;
      let corners: string | undefined;
      if (detail) {
        const image = document.querySelector<HTMLImageElement>(".detail-gallery-current");
        if (image && cover && image.getAttribute("src") === cover) {
          name(image, "product-image");
          corners = getComputedStyle(image).borderRadius;
        }
      } else {
        const card = source?.closest(".showcase-feature, .product-feature, .product-item")
          ?? Array.from(document.querySelectorAll<HTMLElement>("[data-product-slug]"))
            .find(link => link.dataset.productSlug === product.slug);
        if (!card) return;
        name(card.querySelector(".product-name span"), "product-title");
        name(card.querySelector(".product-name .product-icon"), "product-icon");
        const image = card.querySelector<HTMLImageElement>(".product-visual img, .showcase-feature-art img:not(.is-outgoing)");
        const visual = image?.parentElement;
        if ((phase === "from" || root.style.getPropertyValue("--product-corners-from")) && image && visual && cover && image.getAttribute("src") === cover) {
          name(visual, "product-image");
          corners = cardImageCorners(visual);
        }
      }
      if (corners) root.style.setProperty(`--product-corners-${phase}`, corners);
    };
    const update = () => {
      flushSync(() => {
        setPathname(nextPath);
        setRouteTransitioning(Boolean(transition));
      });
      window.scrollTo({ top: scrollPosition, behavior: "instant" });
      if (transition) capture(movingToProduct, "to");
    };
    if (!transition) { update(); return; }
    capture(!movingToProduct, "from");
    transitionActive.current = true;
    const animation = document.startViewTransition(update);
    const cleanup = () => {
      named.forEach(element => { element.style.viewTransitionName = ""; });
      root.style.removeProperty("--product-corners-from");
      root.style.removeProperty("--product-corners-to");
      transitionActive.current = false;
      setRouteTransitioning(false);
    };
    void animation.finished.then(cleanup, cleanup);
  };
  const openProduct = (event: MouseEvent<HTMLAnchorElement>, product: Product) => {
    if (event.defaultPrevented || event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
    event.preventDefault();
    if (transitionActive.current) return;
    history.replaceState({ ...history.state, lyixiScroll: window.scrollY }, "", location.href);
    history.pushState({ lyixiProduct: true }, "", `/product/${product.slug}`);
    changeProductRoute(`/product/${product.slug}`, event.currentTarget);
  };
  const backToProducts = (event: MouseEvent<HTMLAnchorElement>) => {
    if (event.defaultPrevented || event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey || !history.state?.lyixiProduct) return;
    event.preventDefault();
    history.back();
  };
  useEffect(() => {
    let active = true;
    const route = location.pathname.split("/").filter(Boolean);
    setPathname(location.pathname);
    type InitialPage = { path: string; site: SiteContent; products: Product[]; articles: Article[]; pages: ContentPage[] };
    const applyInitialPage = (data: InitialPage) => {
      if (!active) return;
      const next = { ...defaultSite, ...data.site };
      document.documentElement.dataset.siteTheme = next.themeKey === "forest" ? "forest" : "graphite";
      document.documentElement.dataset.markdownTheme = ["compact", "editorial"].includes(next.markdownTheme || "") ? next.markdownTheme : "classic";
      // Commit the name, navigation, carousel, catalog and journal together before showing the page.
      setSite(next); setProducts(data.products); setArticles(data.articles); setPages(data.pages); setReady(true);
    };
    const normalizePath = (value: string) => value.replace(/\/+$/, "") || "/";
    let initial: InitialPage | undefined;
    try {
      const parsed = JSON.parse(document.getElementById("site-bootstrap")?.textContent || "null");
      if (parsed && normalizePath(parsed.path) === normalizePath(location.pathname) && typeof parsed.site?.name === "string"
        && Array.isArray(parsed.products) && Array.isArray(parsed.articles) && Array.isArray(parsed.pages)) initial = parsed;
    } catch { /* Static previews and older server shells use the API fallback below. */ }
    if (initial) applyInitialPage(initial);
    else {
      // Static export compatibility: wait for the complete first view, never display placeholder company data.
      const articlesRequest = !route.length || route[0] === "news"
        ? route[1] ? api<Article>(`/api/site/v1/articles/${encodeURIComponent(route[1])}`).then(item => [item]) : api<Article[]>("/api/site/v1/articles")
        : Promise.resolve<Article[]>([]);
      const pagesRequest = route.length && !["product", "news"].includes(route[0])
        ? api<ContentPage>(`/api/site/v1/pages/${encodeURIComponent(route[0] === "page" ? route[1] : route[0])}`).then(item => [item])
        : Promise.resolve<ContentPage[]>([]);
      const selectedRequest = route[0] === "product" && route[1]
        ? api<Product>(`/api/site/v1/products/${encodeURIComponent(route[1])}`) : Promise.resolve(undefined);
      Promise.all([api<SiteContent>("/api/site/v1/site"), api<Product[]>("/api/site/v1/products"), articlesRequest, pagesRequest, selectedRequest])
        .then(([site, products, articles, pages, selected]) => applyInitialPage({ path: location.pathname, site,
          products: selected && !products.some(item => item.id === selected.id) ? [selected, ...products] : products, articles, pages }))
        .catch(() => {
          if (active) { setRouteFailed(true); setReady(true); if (document.getElementById("seo-content")) document.documentElement.setAttribute("data-site-failed", "true"); }
        });
    }
    return () => {
      active = false;
      document.documentElement.removeAttribute("data-site-failed");
    };
  }, []);
  useEffect(() => {
    if (ready) document.documentElement.setAttribute("data-site-ready", "true");
    return () => document.documentElement.removeAttribute("data-site-ready");
  }, [ready]);
  useEffect(() => {
    const onPopState = (event: PopStateEvent) => {
      // Leave same-page hash navigation to the browser.
      if (location.pathname === pathname) return;
      if (location.pathname === "/" || (location.pathname.startsWith("/product/") && products.some(product => `/product/${product.slug}` === location.pathname))) {
        changeProductRoute(location.pathname, undefined, Number(event.state?.lyixiScroll || 0));
      }
    };
    addEventListener("popstate", onPopState);
    return () => removeEventListener("popstate", onPopState);
  });
  const selectedProduct = path[0] === "product" && path[1] ? products.find(item => item.slug === path[1]) : undefined;
  const selectedArticle = path[0] === "news" && path[1] ? articles.find(item => item.slug === path[1]) : undefined;
  const selectedPage = pages.find(item => item.slug === (path[0] === "page" ? path[1] : path[0]));
  useWebsiteView(!ready || routeFailed ? undefined : selectedProduct ? "PRODUCT" : selectedArticle ? "ARTICLE" : selectedPage ? "PAGE" : undefined,
    (selectedProduct || selectedArticle || selectedPage)?.id);
  if (!ready) return <div className="route-loading" role="status" aria-live="polite">正在打开内容…</div>;
  if (routeFailed) return <><SiteHeader site={site}/><RouteFailure site={site}/></>;
  if (selectedProduct) return <><SiteHeader key={pathname} site={site} titlePaused={routeTransitioning} pageTitle={selectedProduct.name} returnTo={{ label: "返回产品列表", href: "/#products", onClick: backToProducts }} /><ProductDetail key={selectedProduct.id} product={selectedProduct} site={site} products={products} /></>;
  if (selectedArticle) return <><SiteHeader key={pathname} site={site} titlePaused={routeTransitioning} pageTitle={selectedArticle.title} returnTo={{ label: "返回全部动态", href: "/news" }} /><ArticleView article={selectedArticle} site={site} products={products} /></>;
  if (selectedPage) return <><SiteHeader key={pathname} site={site} titlePaused={routeTransitioning} pageTitle={selectedPage.title} returnTo={{ label: "返回首页", href: "/" }} /><PageView page={selectedPage} site={site} products={products}/></>;
  if (path[0] === "product") return <><SiteHeader key={pathname} site={site} titlePaused={routeTransitioning} pageTitle={site.productsHeading?.trim() || "产品列表"} returnTo={{ label: "返回首页", href: "/" }}/><main className="official-home product-directory"><ProductBento products={products} site={site} onOpen={openProduct}/></main><SiteFooter site={site} products={products}/></>;
  if (path[0] === "news") return <><SiteHeader key={pathname} site={site} titlePaused={routeTransitioning} pageTitle={site.newsHeading?.trim() || "动态列表"} returnTo={{ label: "返回首页", href: "/" }} /><NewsDirectory articles={articles} site={site} products={products} /></>;
  let heroSlides: HeroSlide[] = [];
  try {
    const raw = JSON.parse(site.heroCarouselJson || "[]");
    if (Array.isArray(raw)) heroSlides = raw.map((slide: HeroSlide & { productSlug?: string; articleSlug?: string }) => {
      if (slide.type === "product" && slide.productSlug) { const product = products.find(item => item.slug === slide.productSlug); if (product) return { ...slide, title: slide.title || product.name, description: slide.description, imageUrl: slide.imageUrl || getProductCoverUrl(product), href: slide.href || `/product/${product.slug}` }; }
      if (slide.type === "article" && slide.articleSlug) { const article = articles.find(item => item.slug === slide.articleSlug); if (article) return { ...slide, title: slide.title || article.title, description: slide.description, imageUrl: slide.imageUrl || article.coverUrl, href: slide.href || `/news/${article.slug}` }; }
      return slide;
    }).filter((slide: HeroSlide) => slide.title);
  } catch { heroSlides = []; }
  return <><SiteHeader site={site} /><main className="official-home landing-home"><HeroSection content={site} slides={heroSlides} products={products} onOpen={openProduct}/><ProductBento products={products} site={site} onOpen={openProduct}/><CompanyStory site={site} /><Journal articles={articles} site={site} /></main><SiteFooter site={site} products={products} /></>;
}

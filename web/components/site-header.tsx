"use client";

import { useEffect, useRef, useState, type MouseEvent } from "react";
import { Glass } from "./glass";
import { BrandCat } from "./brand-cat";
import { KineticArrow } from "./kinetic-arrow";
import { hasText, parseSiteLinks, type SiteContent } from "@/lib/site-api";

export function SiteHeader({ site, pageTitle, titlePaused = false, returnTo }: {
  site: SiteContent;
  pageTitle?: string;
  titlePaused?: boolean;
  returnTo?: { label: string; href: string; onClick?: (event: MouseEvent<HTMLAnchorElement>) => void };
}) {
  const name = site.name;
  const [headingCovered, setHeadingCovered] = useState(false);
  const showPageTitle = headingCovered && !titlePaused && Boolean(pageTitle);
  const visibleTitle = showPageTitle ? pageTitle : name;
  const links = parseSiteLinks(site.navigationJson);
  const [menuOpen, setMenuOpen] = useState(false);
  const header = useRef<HTMLElement>(null);
  const menuToggle = useRef<HTMLButtonElement>(null);
  const mobileNav = useRef<HTMLElement>(null);
  const desktopNav = useRef<HTMLElement>(null);

  function moveUnderline(link: HTMLAnchorElement | null) {
    const nav = desktopNav.current;
    if (!nav) return;
    nav.toggleAttribute("data-underline", Boolean(link));
    if (!link) return;
    nav.style.setProperty("--underline-x", `${link.offsetLeft}px`);
    nav.style.setProperty("--underline-y", `${link.offsetTop + link.offsetHeight + 8}px`);
    nav.style.setProperty("--underline-width", `${link.offsetWidth}px`);
  }

  function followFocus() {
    moveUnderline(desktopNav.current?.querySelector<HTMLAnchorElement>("a:focus-visible") ?? null);
  }

  function activateBrand(event: MouseEvent<HTMLAnchorElement>) {
    if (returnTo) return returnTo.onClick?.(event);
    if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
    if (location.pathname !== "/" || location.search) return;
    const cat = event.currentTarget.querySelector(".brand-cat");
    if (!cat) return;

    event.preventDefault();
    const reduced = matchMedia("(prefers-reduced-motion: reduce)").matches;
    if (location.hash) history.replaceState(history.state, "", "/");
    window.scrollTo({ top: 0, behavior: reduced ? "instant" : "smooth" });
  }
  useEffect(() => {
    if (!pageTitle || titlePaused) return;
    const heading = document.querySelector<HTMLElement>("main [data-page-title]");
    const bar = header.current?.querySelector<HTMLElement>(".nav-glass");
    if (!heading || !bar) return;

    let frame = 0;
    const scheduleMeasure = () => {
      if (frame) return;
      frame = requestAnimationFrame(() => {
        frame = 0;
        const visibleHeight = heading.getBoundingClientRect().bottom - bar.getBoundingClientRect().bottom;
        setHeadingCovered(covered => visibleHeight <= (covered ? 3 : 0));
      });
    };
    const resize = new ResizeObserver(scheduleMeasure);
    resize.observe(heading);
    resize.observe(bar);
    scheduleMeasure();
    addEventListener("scroll", scheduleMeasure, { passive: true });
    addEventListener("resize", scheduleMeasure);
    return () => {
      cancelAnimationFrame(frame);
      resize.disconnect();
      removeEventListener("scroll", scheduleMeasure);
      removeEventListener("resize", scheduleMeasure);
    };
  }, [pageTitle, titlePaused]);
  useEffect(() => {
    if (!menuOpen) return;
    const closeOnEscape = (event: KeyboardEvent) => {
      if (event.key !== "Escape") return;
      setMenuOpen(false);
      menuToggle.current?.focus();
    };
    const closeOnOutside = (event: PointerEvent) => {
      const target = event.target;
      if (!(target instanceof Node) || menuToggle.current?.contains(target) || mobileNav.current?.contains(target)) return;
      setMenuOpen(false);
    };
    addEventListener("keydown", closeOnEscape);
    document.addEventListener("pointerdown", closeOnOutside, true);
    return () => {
      removeEventListener("keydown", closeOnEscape);
      document.removeEventListener("pointerdown", closeOnOutside, true);
    };
  }, [menuOpen]);
  return <header ref={header} className="site-header" onPointerMove={event => {
    if (event.pointerType !== "mouse") return;
    const glass = event.currentTarget.querySelector<HTMLElement>(".nav-glass");
    if (!glass) return;
    const rect = glass.getBoundingClientRect();
    glass.style.setProperty("--nav-light-x", `${event.clientX - rect.left}px`);
    glass.style.setProperty("--nav-light-y", `${event.clientY - rect.top}px`);
  }}>
    <Glass variant="nav" className="nav-glass">
      <a className={`brand${returnTo ? " brand-return" : ""}`} href={returnTo?.href || "/"} onClick={activateBrand}
        aria-label={returnTo ? `${visibleTitle}，${returnTo.label}` : `${name}首页`}
        title={returnTo ? visibleTitle : undefined}>
        {returnTo ? (
          <span className="brand-return-icon"><KineticArrow direction="left" size={19} /></span>
        ) : hasText(site.logoUrl) && (
          site.logoUrl === "/brand/favicon.png" ? (
            <span className="brand-mark"><BrandCat /></span>
          ) : (
            <span className="brand-mark" data-custom-logo="true"><img src={site.logoUrl} alt="" /></span>
          )
        )}
        {returnTo ? (
          <span className="brand-return-label" data-show-title={showPageTitle} aria-hidden="true">
            <span className="brand-company-name">{name}</span>
            <span className="brand-page-title">{pageTitle}</span>
          </span>
        ) : <span>{name}</span>}
      </a>
      <nav ref={desktopNav} className="desktop-site-nav" aria-label="主导航"
        onPointerLeave={followFocus}
        onBlur={event => {
          if (event.relatedTarget instanceof HTMLAnchorElement && event.currentTarget.contains(event.relatedTarget)) return;
          moveUnderline(event.currentTarget.querySelector<HTMLAnchorElement>("a:hover"));
        }}>
        {links.map((link, index) => <a href={link.url} key={index}
          onPointerEnter={event => {
            if (event.pointerType !== "touch") moveUnderline(event.currentTarget);
          }}
          onFocus={event => {
            if (event.currentTarget.matches(":focus-visible")) moveUnderline(event.currentTarget);
          }}>{link.label}</a>)}
        <span className="desktop-nav-underline" aria-hidden="true" />
      </nav>
      <div className="nav-actions">{links.length > 0 && (
        <button ref={menuToggle} type="button" className="mobile-nav-toggle"
          aria-label={menuOpen ? "关闭导航菜单" : "打开导航菜单"} aria-expanded={menuOpen} aria-controls="mobile-site-nav"
          onPointerEnter={event => {
            if (event.pointerType === "mouse") event.currentTarget.dataset.preview = menuOpen ? "close" : "menu";
          }}
          onPointerLeave={event => delete event.currentTarget.dataset.preview}
          onClick={event => {
            delete event.currentTarget.dataset.preview;
            setMenuOpen(value => !value);
          }}>
          <svg className="mobile-nav-icon" width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" aria-hidden="true" focusable="false">
            <path className="mobile-nav-icon-top" d="M3 6h18" />
            <path className="mobile-nav-icon-middle" d="M3 12h18" />
            <path className="mobile-nav-icon-bottom" d="M3 18h18" />
          </svg>
        </button>
      )}</div>
    </Glass>
    {links.length > 0 && (
      <nav ref={mobileNav} id="mobile-site-nav" className="mobile-site-nav" aria-label="移动端主导航"
        data-open={menuOpen} aria-hidden={!menuOpen} inert={!menuOpen}>
        {links.map((link, index) => <a href={link.url} key={index} onClick={() => setMenuOpen(false)}>{link.label}</a>)}
      </nav>
    )}
  </header>;
}

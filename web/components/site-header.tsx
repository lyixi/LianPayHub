"use client";

import { useEffect, useRef, useState, type MouseEvent } from "react";
import { Menu, X } from "lucide-react";
import { Glass } from "./glass";
import { BrandCat } from "./brand-cat";
import { KineticArrow } from "./kinetic-arrow";
import { hasText, parseSiteLinks, type SiteContent } from "@/lib/site-api";

export function SiteHeader({ site, returnTo }: { site: SiteContent; returnTo?: { label: string; href: string; onClick?: (event: MouseEvent<HTMLAnchorElement>) => void } }) {
  const name = site.name;
  const links = parseSiteLinks(site.navigationJson);
  const [scrolled, setScrolled] = useState(false);
  const [menuOpen, setMenuOpen] = useState(false);
  const menuToggle = useRef<HTMLButtonElement>(null);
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
  useEffect(() => { const update = () => setScrolled(scrollY > 80); update(); addEventListener("scroll", update, { passive: true }); return () => removeEventListener("scroll", update); }, []);
  useEffect(() => {
    if (!menuOpen) return;
    const closeOnEscape = (event: KeyboardEvent) => {
      if (event.key !== "Escape") return;
      setMenuOpen(false);
      menuToggle.current?.focus();
    };
    addEventListener("keydown", closeOnEscape);
    return () => removeEventListener("keydown", closeOnEscape);
  }, [menuOpen]);
  return <header className={`site-header ${scrolled ? "is-scrolled" : ""}`} onPointerMove={event => {
    if (event.pointerType !== "mouse") return;
    const glass = event.currentTarget.querySelector<HTMLElement>(".nav-glass");
    if (!glass) return;
    const rect = glass.getBoundingClientRect();
    glass.style.setProperty("--nav-light-x", `${event.clientX - rect.left}px`);
    glass.style.setProperty("--nav-light-y", `${event.clientY - rect.top}px`);
  }}>
    <Glass variant="nav" boosted={scrolled} className="nav-glass">
      <a className={`brand${returnTo ? " brand-return" : ""}`} href={returnTo?.href || "/"} onClick={activateBrand} aria-label={returnTo?.label || `${name}首页`}>
        {returnTo ? (
          <span className="brand-return-icon"><KineticArrow direction="left" size={19} /></span>
        ) : hasText(site.logoUrl) && (
          site.logoUrl === "/brand/favicon.png" ? (
            <span className="brand-mark"><BrandCat /></span>
          ) : (
            <span className="brand-mark" data-custom-logo="true"><img src={site.logoUrl} alt="" /></span>
          )
        )}
        <span>{returnTo?.label || name}</span>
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
      <div className="nav-actions">{links.length > 0 && <button ref={menuToggle} type="button" className="mobile-nav-toggle" aria-label={menuOpen ? "关闭导航菜单" : "打开导航菜单"} aria-expanded={menuOpen} aria-controls="mobile-site-nav" onClick={() => setMenuOpen(value => !value)}>{menuOpen ? <X size={19} /> : <Menu size={19} />}</button>}</div>
    </Glass>
    {menuOpen && <nav id="mobile-site-nav" className="mobile-site-nav" aria-label="移动端主导航">{links.map((link,index) => <a href={link.url} key={index} onClick={() => setMenuOpen(false)}>{link.label}</a>)}</nav>}
  </header>;
}

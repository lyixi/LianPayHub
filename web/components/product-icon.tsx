"use client";

import { useEffect, useRef, useState, type CSSProperties } from "react";
import { accentHue, logoHue } from "@/lib/logo-hue";
import type { Product } from "@/lib/site-api";

// Only version our own media URLs. Never alter signed or third-party links.
export function productIconUrl(product?: Product) {
  const url = product?.iconUrl;
  if (!url || !product?.updatedAt || !/^\/files\/website\/[^?#]+$/.test(url)) return url;
  return url + "?v=" + encodeURIComponent(product.updatedAt);
}

export function useProductTint(product: Product) {
  const [loaded, setLoaded] = useState<{ url: string; hue?: number }>();
  const observer = useRef<IntersectionObserver | null>(null);
  useEffect(() => () => observer.current?.disconnect(), []);
  const url = productIconUrl(product);
  const hue = url && loaded?.url === url ? loaded.hue : undefined;
  const apply = async (image: HTMLImageElement) => {
    if (!url) return;
    const src = image.src;
    const extracted = await logoHue(image, product.updatedAt);
    if (image.isConnected && image.src === src) {
      setLoaded({ url, hue: extracted ?? accentHue(product.accentColor) });
    }
  };
  return {
    url,
    surface: hue === undefined ? {} : {
      "data-logo-tint": true,
      style: { "--logo-hue": hue } as CSSProperties,
    },
    onReady(image: HTMLImageElement) {
      observer.current?.disconnect();
      // Browsers may suspend offscreen animations. Wait until the icon is
      // actually visible before comparing frames, and skip unseen cards.
      if (typeof IntersectionObserver === "undefined") return void apply(image);
      const watch = new IntersectionObserver(records => {
        if (watch !== observer.current || !records.some(record => record.isIntersecting)) return;
        watch.disconnect();
        void apply(image);
      });
      observer.current = watch;
      watch.observe(image);
    },
  };
}

export function ProductIcon({ url, className = "", onReady }: { url?: string | null; className?: string; onReady?: (image: HTMLImageElement) => void }) {
  const [failedUrl, setFailedUrl] = useState<string>();
  if (!url || url === failedUrl) return null;
  return <img className={`product-icon ${className}`} src={url} alt="" width={56} height={56} decoding="async" onLoad={event => onReady?.(event.currentTarget)} onError={() => setFailedUrl(url)} />;
}

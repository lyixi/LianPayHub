// A colon cannot appear in product slugs. Empty values retain automatic selection.
export const FEATURED_PRODUCT_DISABLED = ":off";

export type SiteContent = Record<string, string | undefined> & { name: string; heroTitle: string; heroDescription: string; heroLocation: string; themeKey?: "graphite" | "forest"; markdownTheme?: "classic" | "compact" | "editorial"; featuredProductSlug?: string; heroCarouselJson?: string; companyPrinciplesJson?: string };
export type ProductAsset = { id: number; url: string; title?: string; altText?: string; sortOrder?: number };
export type ProductAction = { actionId?: string; label: string; url: string; type?: "DOWNLOAD" | "LINK"; channel?: string };
export function safeProductActionUrl(url: string): boolean {
  if (!url || /[\\\x00-\x20\x7f]/.test(url)) return false;
  try { const parsed = new URL(url, "https://local.invalid"); return (url.startsWith("/") ? !url.startsWith("//") : /^https?:\/\//i.test(url)) && ["http:", "https:"].includes(parsed.protocol) && !parsed.username && !parsed.password; } catch { return false; }
}
export type Product = { id: number; viewCount?: number; actionCounts?: Record<string, number>; updatedAt?: string; accentColor?: string | null; appId?: string; slug: string; name: string; tagline: string; summary?: string; content?: string; contentSource?: string; contentFormat?: string; actions?: ProductAction[]; downloadUrl?: string; downloadJson?: string; purchaseUrl?: string; coverUrl?: string; iconUrl?: string | null; mediaJson?: string; previewProject?: string; previewVolume?: string; previewChapter?: string; previewExcerpt?: string; previewInsight?: string; previewChapterTwo?: string; previewExcerptTwo?: string; previewChapterThree?: string; previewExcerptThree?: string; previewBody?: string; status?: string };
export type Article = { id: number; viewCount?: number; slug: string; category: string; title: string; excerpt?: string; content?: string; contentSource?: string; contentFormat?: string; coverUrl?: string; seoTitle?: string; seoDescription?: string; publishedAt?: string; updatedAt?: string; status?: string };
export type ContentPage = { id: number; viewCount?: number; slug: string; title: string; excerpt?: string; content?: string; contentSource?: string; contentFormat?: string; coverUrl?: string; seoTitle?: string; seoDescription?: string; sortOrder?: number; status?: string; updatedAt?: string };

export function getProductCoverUrl(product: Pick<Product, "coverUrl" | "mediaJson">): string | undefined {
  if (product.coverUrl?.trim()) return product.coverUrl;
  try {
    const gallery: unknown = JSON.parse(product.mediaJson || "[]");
    if (Array.isArray(gallery)) return gallery.find((asset): asset is ProductAsset => typeof asset?.url === "string" && !!asset.url.trim())?.url;
  } catch { /* An invalid gallery has no fallback image. */ }
  return undefined;
}

export async function api<T>(path: string, options?: RequestInit): Promise<T> {
  const response = await fetch(path, options);
  const body = await response.json();
  if (!response.ok || body.code !== 0) throw new Error(body.message || "内容加载失败");
  return body.data;
}

export function hasText(value?: string | null): boolean { return Boolean(value?.trim()); }

export function hasRichContent(value?: string | null): boolean {
  if (!value) return false;
  if (/<(?:img|video|audio|source|table|hr)\b/i.test(value)) return true;
  return hasText(value.replace(/<[^>]*>/g, "").replace(/&(?:nbsp|#160|#x[aA]0);/g, " ").replace(/[\u200b-\u200d\ufeff]/g, ""));
}

export type SiteLink = { label: string; url: string };
export function parseSiteLinks(value?: string): SiteLink[] {
  try { const links: unknown = JSON.parse(value || "[]"); return Array.isArray(links) ? links.filter((link): link is SiteLink => typeof link?.label === "string" && hasText(link.label) && typeof link.url === "string" && safeProductActionUrl(link.url)) : []; }
  catch { return []; }
}

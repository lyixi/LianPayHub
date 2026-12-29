// Work in OKLab so light and dark shades of the same ink vote together.
const linear = Array.from({ length: 256 }, (_, byte) => {
  const v = byte / 255;
  return v <= .04045 ? v / 12.92 : ((v + .055) / 1.055) ** 2.4;
});

function pigment(r: number, g: number, b: number) {
  const l = Math.cbrt(.4122214708*r + .5363325363*g + .0514459929*b);
  const m = Math.cbrt(.2119034982*r + .6806995451*g + .1073969566*b);
  const s = Math.cbrt(.0883024619*r + .2817188376*g + .6299787005*b);
  const light = .2104542553*l + .793617785*m - .0040720468*s;
  const a = 1.9779984951*l - 2.428592205*m + .4505937099*s;
  const blue = .0259040371*l + .7827717662*m - .808675766*s;
  const chroma = Math.hypot(a, blue);
  if (light < .18 || light > .97 || chroma < .035) return null;
  return { hue: (Math.atan2(blue, a) * 180 / Math.PI + 360) % 360, chroma };
}

export function accentHue(hex?: string | null) {
  if (!hex || !/^#[\da-f]{6}$/i.test(hex)) return undefined;
  const rgb = parseInt(hex.slice(1), 16);
  return pigment(linear[rgb >> 16], linear[(rgb >> 8) & 255], linear[rgb & 255])?.hue;
}

// Smooth neighboring hues in a circular histogram. Keep area and chroma
// separate: a large area of pale ink can outweigh a tiny saturated detail.
export function dominantHue(pixels: Uint8ClampedArray) {
  const area = new Float64Array(72);
  const strength = new Float64Array(72);
  let visible = 0;
  for (let i = 0; i < pixels.length; i += 4) {
    const alpha = pixels[i + 3] / 255;
    if (alpha < .35) continue;
    visible += alpha;
    const color = pigment(linear[pixels[i]], linear[pixels[i+1]], linear[pixels[i+2]]);
    if (!color) continue;
    const bin = Math.round(color.hue / 5) % 72;
    area[bin] += alpha;
    strength[bin] += alpha * Math.min(1, (color.chroma - .035) / .11);
  }

  const scores = new Float64Array(72);
  let total = 0;
  for (let i = 0; i < area.length; i++) {
    if (!area[i]) continue;
    const score = Math.sqrt(area[i] * strength[i]);
    total += score;
    for (let d = -5; d <= 5; d++) {
      scores[(i + d + 72) % 72] += score * (1 - Math.abs(d) / 6);
    }
  }
  const peak = Math.max(...scores);
  // Tiny flecks, noisy rainbows and near-ties between unrelated inks are
  // poor brand signals. A transparent margin never counts against the mark.
  if (peak < Math.max(4, visible * .01, total * .22)) return undefined;
  const winner = scores.indexOf(peak);
  if (scores.some((value, i) => {
    const distance = Math.abs(i - winner);
    return Math.min(distance, 72 - distance) >= 14 && value >= peak * .9;
  })) return undefined;
  return winner * 5;
}

// Persist only the hue, never pixels or theme colors. Null caches a neutral result.
const storageKey = "lyixi.logo-hues.v2";
const lifetime = 86400000;
const limit = 100;
type Entry = { hue: number | null; expires: number };
let cache: Map<string, Entry> | undefined;

function entries() {
  if (cache) return cache;
  cache = new Map();
  try {
    const rows = JSON.parse(localStorage.getItem(storageKey) || "[]");
    for (const [url, entry] of rows.slice(-limit)) {
      if (typeof url === "string" && Number.isFinite(entry?.expires) && entry.expires > Date.now()
          && (entry.hue === null || (Number.isFinite(entry.hue) && entry.hue >= 0 && entry.hue < 360))) {
        cache.set(url, entry);
      }
    }
  } catch { /* Private browsing and corrupted caches fall back to memory. */ }
  return cache;
}

function remember(url: string, hue: number | undefined) {
  const saved = entries();
  if (!url || url.length > 1024 || !/^https?:/.test(url)) return;
  saved.delete(url);
  if (saved.size >= limit) saved.delete(saved.keys().next().value!);
  saved.set(url, { hue: hue ?? null, expires: Date.now() + lifetime });
  try {
    localStorage.setItem(storageKey, JSON.stringify([...saved]));
  } catch { /* Memory caching still works when storage is full or disabled. */ }
}

export async function logoHue(image: HTMLImageElement, revision?: string) {
  const src = image.currentSrc || image.src;
  const url = revision ? src + "#updated=" + encodeURIComponent(revision) : src;
  const hit = entries().get(url);
  if (hit && hit.expires > Date.now()) return hit.hue ?? undefined;
  const canvas = document.createElement("canvas");
  // Sample large or vector originals at a higher resolution to retain fine
  // strokes. Potentially animated images get one extra sample on a cache miss.
  const vector = /\.svg(?:[?#]|$)/i.test(src);
  const size = vector ? 192 : Math.min(160, Math.max(40, image.naturalWidth, image.naturalHeight));
  canvas.width = canvas.height = size;
  const ctx = canvas.getContext("2d");
  if (!ctx) return undefined;
  const sample = () => {
    ctx.clearRect(0, 0, size, size);
    ctx.drawImage(image, 0, 0, size, size);
    return dominantHue(ctx.getImageData(0, 0, size, size).data);
  };
  let hue: number | undefined;
  try {
    hue = sample();
    if (hue !== undefined && /\.(svg|gif|webp|apng)(?:[?#]|$)/i.test(src)) {
      await new Promise(resolve => setTimeout(resolve, 280));
      if (!image.isConnected || (image.currentSrc || image.src) !== src) return undefined;
      const next = sample();
      const delta = next === undefined ? 180 : Math.abs(next - hue);
      if (Math.min(delta, 360 - delta) > 25) hue = undefined;
    }
  } catch {
    // A transient readback error is not a reliable neutral result.
    return undefined;
  }
  remember(url, hue);
  return hue;
}

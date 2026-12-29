"use client";

import { useEffect } from "react";

type ViewKind = "PRODUCT" | "ARTICLE" | "PAGE";
type WebsiteEvent = { kind: ViewKind; id: number } | { kind: "ACTION"; id: number; actionId: string };
const sent = new Map<string, number>();
let visitor = "";

function visitorId() {
  if (visitor) return visitor;
  try {
    visitor = localStorage.getItem("websiteVisitor") || "";
  } catch { /* Private browsing can disable storage. */ }
  if (!visitor) {
    const bytes = crypto.getRandomValues(new Uint8Array(16));
    bytes[6] = (bytes[6] & 15) | 64;
    bytes[8] = (bytes[8] & 63) | 128;
    visitor = Array.from(bytes, (byte, index) =>
      ([4, 6, 8, 10].includes(index) ? "-" : "") + byte.toString(16).padStart(2, "0")).join("");
    try { localStorage.setItem("websiteVisitor", visitor); } catch { /* Use in-memory id. */ }
  }
  return visitor;
}

export function trackWebsiteEvent(event: WebsiteEvent) {
  const key = "websiteEvent:" + JSON.stringify(event);
  const now = Date.now();
  try {
    if (localStorage.getItem("websiteAdminToken")) return;
    if (Number(localStorage.getItem(key)) > now) return;
  } catch { /* Server deduplication still applies. */ }
  if ((sent.get(key) || 0) > now) return;
  sent.set(key, now + 60000);
  void fetch("/api/site/v1/events", {
    method: "POST", keepalive: true, headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ ...event, visitor: visitorId() }),
  }).then(response => {
    if (response.status !== 204) return;
    // Short local suppression only. The server owns the actual counting window.
    try { localStorage.setItem(key, String(now + 60000)); } catch { /* Storage unavailable. */ }
  }).catch(() => sent.delete(key));
}

export function useWebsiteView(kind?: ViewKind, id?: number) {
  useEffect(() => {
    if (!kind || !id) return;
    const report = () => {
      if (document.visibilityState === "visible") {
        document.removeEventListener("visibilitychange", report);
        trackWebsiteEvent({ kind, id });
      }
    };
    document.addEventListener("visibilitychange", report);
    report();
    return () => document.removeEventListener("visibilitychange", report);
  }, [kind, id]);
}

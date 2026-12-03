"use client";

import DOMPurify from "dompurify";
import { useMemo } from "react";
import { hasRichContent } from "@/lib/site-api";

function escapeHtml(value: string) {
  return value.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;").replace(/'/g, "&#039;");
}

function normalizeContent(content: string) {
  if (/<[a-z][\s\S]*>/i.test(content)) return content;
  return content.split(/\n{2,}/).filter(Boolean).map(paragraph => `<p>${escapeHtml(paragraph).replace(/\n/g, "<br>")}</p>`).join("");
}

function enforceSafeLinks(html: string) {
  return html.replace(/<a\b([^>]*)>/gi, (_match, attributes: string) => {
    const cleaned = attributes.replace(/\s(?:target|rel)=(?:"[^"]*"|'[^']*')/gi, "");
    return `<a${cleaned} target="_blank" rel="noopener noreferrer">`;
  });
}

export function RichTextContent({ content, className = "" }: { content?: string; className?: string }) {
  const safeHtml = useMemo(() => DOMPurify.sanitize(normalizeContent(content || ""), {
    USE_PROFILES: { html: true },
    ADD_TAGS: ["video", "source"],
    ADD_ATTR: ["target", "rel", "controls", "preload", "playsinline", "poster", "src", "type"],
    FORBID_TAGS: ["script", "style", "iframe", "object", "embed", "form"],
    FORBID_ATTR: ["style"],
  }), [content]);

  const linkedHtml = useMemo(() => enforceSafeLinks(safeHtml), [safeHtml]);

  if (!hasRichContent(linkedHtml)) return null;
  return <div className={`rich-text-content ${className}`} dangerouslySetInnerHTML={{ __html: linkedHtml }}/>;
}

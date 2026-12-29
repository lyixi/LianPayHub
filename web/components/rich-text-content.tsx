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

// CommonMark can put linked images, text and soft breaks in one paragraph.
// CSS :only-child cannot distinguish text siblings from a standalone image.
function markInlineImages(root: HTMLElement) {
  const blocks = "p,li,td,th,h1,h2,h3,h4,h5,h6,blockquote,div,figure,figcaption,br";
  let images: HTMLImageElement[] = [];
  let hasText = false;
  function finishLine() {
    if (hasText) images.forEach(image => image.classList.add("rich-inline-image"));
    images = [];
    hasText = false;
  }
  function visit(node: Node) {
    if (node.nodeType === Node.TEXT_NODE) {
      (node.textContent || "").split("\n").forEach((line, index) => {
        if (index) finishLine();
        if (line.trim()) hasText = true;
      });
    } else if (node instanceof HTMLImageElement) {
      node.classList.remove("rich-inline-image");
      images.push(node);
    } else if (node instanceof HTMLElement) {
      const boundary = node.matches(blocks);
      if (boundary) finishLine();
      node.childNodes.forEach(visit);
      if (boundary) finishLine();
    }
  }
  root.childNodes.forEach(visit);
  finishLine();
}

export function RichTextContent({ content, className = "" }: { content?: string; className?: string }) {
  const linkedHtml = useMemo(() => {
    const root = DOMPurify.sanitize(normalizeContent(content || ""), {
      RETURN_DOM: true,
      USE_PROFILES: { html: true },
      ADD_TAGS: ["video", "source"],
      ADD_ATTR: ["target", "rel", "controls", "preload", "playsinline", "poster", "src", "type"],
      FORBID_TAGS: ["script", "style", "iframe", "object", "embed", "form"],
      FORBID_ATTR: ["style"],
    });
    if (!(root instanceof HTMLElement)) return "";
    root.querySelectorAll("a").forEach(link => {
      link.target = "_blank";
      link.rel = "noopener noreferrer";
    });
    if (root.querySelector("img")) markInlineImages(root);
    return root.innerHTML;
  }, [content]);

  if (!hasRichContent(linkedHtml)) return null;
  return <div className={`rich-text-content ${className}`} dangerouslySetInnerHTML={{ __html: linkedHtml }}/>;
}

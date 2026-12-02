"use client";

import { useState } from "react";

export function ProductIcon({ url, className = "" }: { url?: string | null; className?: string }) {
  const [failedUrl, setFailedUrl] = useState<string>();
  if (!url || url === failedUrl) return null;
  return <img className={`product-icon ${className}`} src={url} alt="" width={56} height={56} decoding="async" onError={() => setFailedUrl(url)} />;
}

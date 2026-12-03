"use client";

import { useEffect, useState } from "react";
import { createPortal } from "react-dom";
import { Save } from "lucide-react";

type Props = { form: string; saving: boolean; disabled?: boolean; error?: string; status?: string; className?: string };

/** Keep page-level form actions in the sticky workspace header. */
export function AdminSaveActions({ form, saving, disabled, error, status, className = "" }: Props) {
  const [host,setHost]=useState<HTMLElement | null>(null);
  useEffect(()=>{setHost(document.getElementById("admin-page-actions"))},[]);
  if(!host)return null;
  return createPortal(<div className={`admin-save-actions ${className}`}>
    {status && <span className="admin-save-status" role="status" aria-live="polite">{status}</span>}
    <button className="admin-primary" type="submit" form={form} disabled={saving || disabled} aria-busy={saving}><Save size={15}/>{saving?"保存中…":"保存"}</button>
    {error && <p className="admin-save-error" role="alert">{error}</p>}
  </div>,host);
}

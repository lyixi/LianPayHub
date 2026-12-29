"use client";

import { ArrowDownRight, Pencil, Plus, Trash2 } from "lucide-react";
import { useEffect, useState, type FormEvent } from "react";

type Draft = { sourceUrl: string; targetUrl: string; statusCode: number; enabled: boolean };
type Redirect = Draft & { id: number };
type Request = <T>(path: string, token: string, options?: RequestInit) => Promise<T>;
const endpoint = "/admin/api/website/redirects";
const blank: Draft = { sourceUrl: "", targetUrl: "", statusCode: 301, enabled: true };

export function WebsiteRedirects({ token, request, notify, allowed }: {
  allowed: (key: string) => boolean;
  token: string;
  request: Request;
  notify: (message: string, tone?: "success" | "error") => void;
}) {
  const [rules, setRules] = useState<Redirect[]>([]);
  const [draft, setDraft] = useState<Draft | null>(null);
  const [id, setId] = useState<number | null>(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;
    request<Redirect[]>(endpoint, token).then(items => {
      if (active) setRules(items);
    }).catch(reason => { if (active) setError(reason.message); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [token, request]);

  function edit(rule?: Redirect) {
    setDraft(rule ? { sourceUrl: rule.sourceUrl, targetUrl: rule.targetUrl, statusCode: rule.statusCode, enabled: rule.enabled } : blank);
    setId(rule?.id ?? null);
    setError("");
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!draft || busy) return;
    setBusy(true);
    setError("");
    try {
      const saved = await request<Redirect>(id === null ? endpoint : `${endpoint}/${id}`, token, {
        method: id === null ? "POST" : "PUT", body: JSON.stringify(draft),
      });
      setRules(items => id === null ? [saved, ...items] : items.map(item => item.id === id ? saved : item));
      setDraft(null);
      notify("跳转规则已保存");
    } catch (reason) {
      setError((reason as Error).message);
    } finally {
      setBusy(false);
    }
  }

  async function remove(rule: Redirect) {
    if (busy || !window.confirm(`删除「${rule.sourceUrl}」的跳转规则？`)) return;
    setBusy(true);
    setError("");
    try {
      await request(`${endpoint}/${rule.id}`, token, { method: "DELETE" });
      setRules(items => items.filter(item => item.id !== rule.id));
      if (id === rule.id) setDraft(null);
      notify("跳转规则已删除");
    } catch (reason) {
      setError((reason as Error).message);
    } finally {
      setBusy(false);
    }
  }

  return <section className="admin-view redirect-admin">
    <div className="view-toolbar"><button className="admin-primary" type="button" hidden={!allowed("redirects.create")} disabled={busy} onClick={() => edit()}><Plus size={16}/>新建跳转</button></div>
    {draft && <form className="admin-card site-settings-form redirect-editor" onSubmit={save}>
      <h2>{id === null ? "新建跳转" : "编辑跳转"}</h2>
      <label>旧链接 <input autoFocus required maxLength={2048} placeholder="https://lyixi.com/?type=productinfo&S_id=100" value={draft.sourceUrl} onChange={event => setDraft({ ...draft, sourceUrl: event.target.value })}/></label>
      <label>目标链接 <input required maxLength={2048} placeholder="/product/writing-world" value={draft.targetUrl} onChange={event => setDraft({ ...draft, targetUrl: event.target.value })}/></label>
      <div className="redirect-editor-options">
        <label>跳转类型<select value={draft.statusCode} onChange={event => setDraft({ ...draft, statusCode: Number(event.target.value) })}>
          <option value={301}>301 永久跳转</option><option value={302}>302 临时跳转</option>
        </select></label>
        <label className="redirect-enabled"><input type="checkbox" checked={draft.enabled} onChange={event => setDraft({ ...draft, enabled: event.target.checked })}/>启用</label>
      </div>
      <div className="row-buttons"><button className="admin-secondary" type="button" disabled={busy} onClick={() => { setDraft(null); setError(""); }}>取消</button><button className="admin-primary" type="submit" disabled={busy}>保存</button></div>
    </form>}
    {error && <p role="alert">{error}</p>}
    <div className="admin-table">
      {loading ? <div className="admin-empty">正在读取跳转规则…</div> :
        rules.length === 0 ? <div className="admin-empty">暂无跳转规则</div> :
        rules.map(rule => <div key={rule.id} className="admin-row redirect-row">
          <div className="redirect-addresses"><b>{rule.sourceUrl}</b><small><ArrowDownRight size={14} aria-hidden/> {rule.targetUrl}</small></div>
          <span className={`admin-status ${rule.enabled ? "is-live" : ""}`}>{rule.statusCode} · {rule.enabled ? "已启用" : "已停用"}</span>
          <div className="row-buttons">
            <button type="button" hidden={!allowed("redirects.update")} disabled={busy} onClick={() => edit(rule)}><Pencil size={15} aria-hidden/><span>编辑</span></button>
            <button type="button" className="danger" hidden={!allowed("redirects.delete")} disabled={busy} onClick={() => void remove(rule)}><Trash2 size={15} aria-hidden/><span>删除</span></button>
          </div>
        </div>)}
    </div>
  </section>;
}

"use client";

import { AdminHint } from "./admin-hint";
import { Check, Copy, Download, KeyRound, Plus, RefreshCw, Trash2 } from "lucide-react";
import { useEffect, useState } from "react";

type KeyInfo = { id: number; name: string; key_prefix: string; permissions: string; product_slugs?: string | null; expires_at?: string | null; enabled: boolean | number; };
type Call = { id: number; key_id: number | null; request_id?: string; method: string; path: string; remote_ip?: string; status_code: number; duration_ms: number; created_at: string; run_id?: string; source_revision?: string; change_reason?: string; idempotency_key?: string; replayed?: boolean };
type ProductOption = { slug: string; name: string; status: string };
const groups: [string, [string, string][]][] = [
  ["产品", [["products.read", "读取"], ["products.create", "新增"], ["products.update", "修改"], ["products.delete", "删除"], ["products.publish", "发布/撤回"]]],
  ["文章", [["articles.read", "读取"], ["articles.create", "新增"], ["articles.update", "修改"], ["articles.delete", "删除"], ["articles.publish", "发布/撤回"]]],
  ["页面", [["pages.read", "读取"], ["pages.create", "新增"], ["pages.update", "修改"], ["pages.delete", "删除"], ["pages.publish", "发布/撤回"]]],
  ["资源", [["media.read", "读取"], ["media.upload", "上传"], ["media.update", "修改"], ["media.delete", "删除"]]],
  ["站点", [["site.read", "读取"], ["site.update", "修改"]]],
  ["链接跳转", [["redirects.read", "读取"], ["redirects.create", "新增"], ["redirects.update", "修改与启停"], ["redirects.delete", "删除"]]],
  ["版本发布", [["releases.read", "读取"], ["releases.create", "新增"], ["releases.activate", "启用/回退/撤下"], ["releases.delete", "删除"]]],
  ["咨询线索", [["leads.read", "读取"], ["leads.update", "处理"]]],
  ["调用记录", [["audit.read", "读取自身记录"]]],
];
async function api<T>(path: string, token: string, options: RequestInit = {}): Promise<T> {
  const response = await fetch(path, { ...options, headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json", ...options.headers } });
  const body = await response.json();
  if (!response.ok || body.code !== 0) throw new Error(body.message || "请求失败");
  return body.data;
}

export function WebsiteAutomationKeys({ token, notify, allowed }: { allowed: (key:string)=>boolean; token: string; notify: (message: string) => void }) {
  const [keys, setKeys] = useState<KeyInfo[]>([]);
  const [permissions, setPermissions] = useState<string[]>(["products.read", "products.update"]);
  const [name, setName] = useState("");
  const [productSlugs, setProductSlugs] = useState<string[]>([]);
  const [productOptions, setProductOptions] = useState<ProductOption[]>([]);
  const [scopeOpen, setScopeOpen] = useState(false);
  const [expiresAt, setExpiresAt] = useState("");
  const [secret, setSecret] = useState("");
  const [busy, setBusy] = useState(false);
  const [calls, setCalls] = useState<Call[]>([]);
  const [keyId, setKeyId] = useState("");
  const [page, setPage] = useState(0);
  const [runId, setRunId] = useState("");
  const [failuresOnly, setFailuresOnly] = useState(false);
  const [tab, setTab] = useState<"keys" | "calls">("keys");
  const refreshKeys = async () => setKeys(await api<KeyInfo[]>("/admin/api/website/automation-keys", token));
  const refreshProducts = async () => setProductOptions(await api<ProductOption[]>("/admin/api/website/automation-keys/products", token));
  const refreshCalls = async () => setCalls(await api<Call[]>(`/admin/api/website/automation-keys/calls?page=${page}&size=20${keyId ? `&keyId=${keyId}` : ""}${runId ? `&runId=${encodeURIComponent(runId)}` : ""}&failuresOnly=${failuresOnly}`, token));
  useEffect(() => { Promise.all([refreshKeys(), allowed("products.read") && refreshProducts()]).catch(error => notify(error.message)); }, [token]);
  useEffect(() => { if (tab === "calls") refreshCalls().catch(error => notify(error.message)); }, [tab, page, keyId, runId, failuresOnly, token]);
  const toggle = (code: string) => setPermissions(current => current.includes(code) ? current.filter(value => value !== code) : [...current, code]);
  const create = async (event: React.FormEvent) => {
    event.preventDefault(); setBusy(true);
    try {
      const scoped = productSlugs.length > 0;
      const granted = scoped ? permissions.filter(value => value.startsWith("products.") || value.startsWith("releases.") || value.startsWith("media.") || value === "audit.read") : permissions;
      const result = await api<{ key: string }>("/admin/api/website/automation-keys", token, { method: "POST", body: JSON.stringify({ name, permissions: granted, productSlugs: scoped ? productSlugs : null, expiresAt: expiresAt || null }) });
      setSecret(result.key); setName(""); setPermissions(["products.read", "products.update"]); setProductSlugs([]); setExpiresAt(""); await refreshKeys();
    } catch (error) { notify((error as Error).message); }
    finally { setBusy(false); }
  };
  const setEnabled = async (item: KeyInfo) => {
    try { await api(`/admin/api/website/automation-keys/${item.id}/status`, token, { method: "PATCH", body: JSON.stringify({ enabled: !item.enabled }) }); await refreshKeys(); }
    catch (error) { notify((error as Error).message); }
  };
  const deleteKey = async (item: KeyInfo) => {
    if (!window.confirm(`确定删除已禁用的 Key「${item.name}」？此操作无法撤销，调用记录会保留。`)) return;
    try {
      await api(`/admin/api/website/automation-keys/${item.id}`, token, { method: "DELETE" });
      if (keyId === String(item.id)) setKeyId("");
      await refreshKeys();
      notify("Key 已删除");
    } catch (error) { notify((error as Error).message); }
  };
  return <section className="admin-view automation-view">
    <div className="automation-tabs" role="tablist"><button className={tab === "keys" ? "active" : ""} onClick={() => setTab("keys")}>API Key</button><button className={tab === "calls" ? "active" : ""} onClick={() => setTab("calls")}>调用记录</button></div>
    {tab === "keys" && <>
      {secret && <div className="automation-secret"><Check size={17}/><strong>仅显示一次</strong><code>{secret}</code><button type="button" onClick={async () => { await navigator.clipboard.writeText(secret); notify("已复制 Key"); }} title="复制 Key"><Copy size={16}/></button><button type="button" onClick={() => setSecret("")} title="关闭">×</button></div>}
      {allowed("automation.create") && <form className="automation-form" onSubmit={create}><div className="automation-fields"><label>名称 <b className="required-mark">*</b><input value={name} onChange={event => setName(event.target.value)} maxLength={100} required placeholder="例如：拾年发布 Agent"/></label><div className="automation-scope-field"><span><AdminHint text="不选择产品表示不限产品。选择后仅能授予相关产品、资源和版本权限。">产品范围</AdminHint></span><button type="button" className="automation-scope-trigger" aria-expanded={scopeOpen} onClick={() => setScopeOpen(value => !value)}>{productSlugs.length ? `已选 ${productSlugs.length} 个产品` : "全部产品"}<span>▾</span></button>{scopeOpen && <div className="automation-scope-menu">{productOptions.map(product => <label key={product.slug}><input type="checkbox" checked={productSlugs.includes(product.slug)} onChange={() => setProductSlugs(current => current.includes(product.slug) ? current.filter(item => item !== product.slug) : [...current, product.slug])}/><span>{product.name}</span><small>{product.slug}</small></label>)}{!productOptions.length && <small>当前没有产品</small>}</div>}</div><label>过期时间<input type="datetime-local" value={expiresAt} onChange={event => setExpiresAt(event.target.value)}/></label></div>
        <div className="automation-permissions">{groups.map(([label, entries]) => <fieldset key={label}><legend>{label}</legend><div>{entries.map(([code, title]) => { const allowed = productSlugs.length === 0 || code.startsWith("products.") || code.startsWith("releases.") || code.startsWith("media.") || code === "audit.read"; return <label key={code}><input type="checkbox" checked={permissions.includes(code) && allowed} disabled={!allowed} onChange={() => toggle(code)}/><span>{title}</span></label>; })}</div></fieldset>)}</div>
        <button className="admin-primary" disabled={busy || !permissions.length}><Plus size={16}/>{busy ? "创建中" : "创建 Key"}</button></form>}
      <div className="automation-list-head"><h2>已创建的 Key</h2><button type="button" onClick={() => refreshKeys().catch(error => notify(error.message))} title="刷新"><RefreshCw size={16}/></button></div>
      <div className="automation-key-list">{keys.map(item => { const scopes = item.product_slugs ? item.product_slugs.split(",") : []; return <article key={item.id}><KeyRound size={18}/><div><strong>{item.name}</strong><small>{item.key_prefix}… · {scopes.length ? `产品：${scopes.map(slug => productOptions.find(p => p.slug === slug)?.name || slug).join("、")}` : "全部资源"}</small><span>{item.permissions.split(",").join(" · ")}</span></div><div className="automation-key-actions">{!item.enabled && <button type="button" hidden={!allowed("automation.delete")} className="automation-key-delete" onClick={() => deleteKey(item)} title="删除 Key" aria-label={`删除 ${item.name}`}><Trash2 size={16}/></button>}<time>{item.enabled ? item.expires_at ? `已启用 · 到期 ${String(item.expires_at).replace("T", " ").slice(0, 16)}` : "已启用 · 长期有效" : "已禁用"}</time><label className="automation-toggle" title={item.enabled ? "禁用 Key" : "启用 Key"}><input type="checkbox" disabled={!allowed("automation.update")} checked={!!item.enabled} onChange={() => setEnabled(item)}/><span/></label></div></article>; })}{!keys.length && <p>还没有 API Key。</p>}</div>
      <section className="automation-agent-docs"><h2><AdminHint text="将地址与 API Key 配置到客户端，可用工具由 Key 权限决定。">MCP 接入</AdminHint></h2><div><code>{typeof window === "undefined" ? "" : `${window.location.origin}/mcp/website`}</code><button type="button" onClick={async () => { await navigator.clipboard.writeText(`${location.origin}/mcp/website`); notify("MCP 地址已复制"); }} title="复制 MCP 地址"><Copy size={16}/></button></div><pre>{`[mcp_servers.lyixi_website]\nurl = "${typeof window === "undefined" ? "https://your-domain" : window.location.origin}/mcp/website"\nhttp_headers = { Authorization = "Bearer <API_KEY>" }`}</pre><div><code>{typeof window === "undefined" ? "" : `${window.location.origin}/skills/lyixi-website-automation/SKILL.md`}</code><button type="button" onClick={async () => { await navigator.clipboard.writeText(`${location.origin}/skills/lyixi-website-automation/SKILL.md`); notify("Skill 地址已复制"); }} title="复制 Skill 地址"><Copy size={16}/></button><a href="/skills/lyixi-website-automation/SKILL.md" download="SKILL.md" title="下载 Skill" aria-label="下载 Skill"><Download size={16}/></a></div></section>
    </>}
    {tab === "calls" && <><div className="automation-log-toolbar"><select aria-label="筛选 API Key" value={keyId} onChange={event => { setPage(0); setKeyId(event.target.value); }}><option value="">全部 Key</option>{keys.map(item => <option value={item.id} key={item.id}>{item.name}</option>)}</select><input aria-label="运行标识" placeholder="运行标识" value={runId} maxLength={128} onChange={event => { setPage(0); setRunId(event.target.value); }}/><label><input type="checkbox" checked={failuresOnly} onChange={event => { setPage(0); setFailuresOnly(event.target.checked); }}/>仅失败</label><button type="button" onClick={() => refreshCalls().catch(error => notify(error.message))} title="刷新"><RefreshCw size={16}/></button></div><div className="automation-log-list">{calls.map(item => <div key={item.id}><time>{String(item.created_at).replace("T", " ").slice(0, 19)}</time><b>{item.method}</b><code title={[item.request_id, item.run_id, item.source_revision, item.change_reason, item.idempotency_key].filter(Boolean).join(" · ")}>{item.path}<small>{item.run_id || item.request_id}{item.replayed ? " · 重放" : ""}</small></code><span className={item.status_code >= 400 ? "error" : ""}>{item.status_code}</span><small>{item.remote_ip || "-"} · {item.duration_ms} ms</small></div>)}{!calls.length && <p>暂无调用记录。</p>}</div><div className="automation-pages"><button type="button" disabled={page === 0} onClick={() => setPage(page - 1)}>上一页</button><span>第 {page + 1} 页</span><button type="button" disabled={calls.length < 20} onClick={() => setPage(page + 1)}>下一页</button></div></>}
  </section>;
}

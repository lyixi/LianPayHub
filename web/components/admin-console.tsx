"use client";

import { closestCenter, DndContext, type DragEndEvent, KeyboardSensor, PointerSensor, useSensor, useSensors } from "@dnd-kit/core";
import { arrayMove, SortableContext, sortableKeyboardCoordinates, useSortable, verticalListSortingStrategy } from "@dnd-kit/sortable";
import { CSS } from "@dnd-kit/utilities";
import { ArrowRight, BookOpen, Boxes, Check, ChevronDown, ChevronRight, ChevronUp, Clipboard, ExternalLink, FileArchive, FileText, GripVertical, Home, ImageIcon, KeyRound, Link2, LayoutDashboard, LogOut, Menu, MessageSquare, Pencil, Plus, Save, Settings, Trash2, Upload, X } from "lucide-react";
import dynamic from "next/dynamic";
import { useEffect, useMemo, useRef, useState } from "react";
import { Glass } from "./glass";
import { AdminSaveActions } from "./admin-save-actions";
import { AdminHint } from "./admin-hint";
import { WebsiteSettings } from "./website-settings";
import { WebsiteRedirects } from "./website-redirects";
import { WebsiteAutomationKeys } from "./website-automation-keys";
import { ProductIcon } from "./product-icon";
import { FEATURED_PRODUCT_DISABLED, getProductCoverUrl, type Article, type ContentPage, type Product, type ProductAction, type SiteContent } from "@/lib/site-api";

const WebsiteTraffic = dynamic(() => import("./website-traffic").then(module => module.WebsiteTraffic), { ssr: false });

const RichTextEditor = dynamic(() => import("./rich-text-editor").then(module => module.RichTextEditor), {
  ssr: false,
  loading: () => <div className="rich-editor-loading">正在准备编辑器…</div>,
});

type Lead = { id: number; name: string; contact: string; subject?: string; message: string; status: string; createdAt?: string };
type Media = { id: number; url: string; fileName: string; contentType: string; sizeBytes: number; sha256?: string; title?: string; altText?: string; description?: string; createdAt?: string };
type Tab = "dashboard" | "products" | "posts" | "pages" | "media" | "content" | "leads" | "settings" | "automation" | "redirects";
const nav: [Tab, string, React.ElementType][] = [["dashboard","工作台",LayoutDashboard],["content","首页内容",Home],["products","产品管理",Boxes],["posts","文章管理",FileText],["pages","独立页面",BookOpen],["media","媒体库",ImageIcon],["leads","咨询线索",MessageSquare],["redirects","链接跳转",Link2],["automation","API Key",KeyRound],["settings","站点设置",Settings]];

async function request<T>(path: string, token: string, options: RequestInit = {}): Promise<T> {
  const headers: Record<string,string> = { ...(token ? { Authorization: `Bearer ${token}` } : {}), ...((options.headers || {}) as Record<string,string>) };
  if (!(options.body instanceof FormData)) headers["Content-Type"] = "application/json";
  const response = await fetch(path, { ...options, headers });
  const text = await response.text();
  if (response.status === 403 && text.trim() === "Invalid CORS request") {
    throw new Error(`服务器拒绝了来自 ${window.location.origin} 的请求，请检查反向代理和跨域配置。`);
  }
  let body;
  try {
    body = JSON.parse(text);
  } catch {
    throw new Error(`后台返回异常（HTTP ${response.status}），请检查服务和反向代理。`);
  }
  if (!response.ok || body?.code !== 0) throw new Error(body?.message || "请求失败");
  return body.data;
}

function SortableProduct({ canEdit, canDelete, product, onEdit, onStatus, onDelete, pending }: { canEdit:boolean; canDelete:boolean; product: Product & { status?: string; updatedAt?: string }; onEdit: () => void; onStatus: () => void; onDelete: () => void; pending: boolean }) {
  const { attributes, listeners, setNodeRef, transform, transition } = useSortable({ id: product.id, disabled: !canEdit });
  return <div ref={setNodeRef} style={{ transform: CSS.Transform.toString(transform), transition }} className="admin-row product-admin-row"><button disabled={!canEdit} className="drag-handle" {...attributes} {...listeners}><GripVertical size={16} /></button><span className="product-avatar">{product.iconUrl ? <ProductIcon url={product.iconUrl}/> : product.name.slice(0,1)}</span><div><b>{product.name}</b><small>{(product.viewCount ?? 0).toLocaleString()} 次浏览 · /{product.slug}</small></div><span className={`admin-status ${product.status === "PUBLISHED" ? "is-live" : ""} ${pending ? "is-changing" : ""}`}>{pending ? "处理中" : product.status === "PUBLISHED" ? "已发布" : "草稿"}</span><small>{String(product.updatedAt || "").replace("T"," ").slice(0,16)}</small><div className="row-buttons"><button hidden={!canEdit} onClick={onEdit} title="编辑" disabled={pending}><Pencil size={15}/></button><button hidden={!canEdit} onClick={onStatus} disabled={pending} aria-busy={pending}>{pending ? "处理中…" : product.status === "PUBLISHED" ? "撤回" : "发布"}</button><button hidden={!canDelete} className="danger" onClick={onDelete} title="删除" disabled={pending}><Trash2 size={15}/></button></div></div>;
}

function parseProductMedia(value?: string) { try { const parsed = JSON.parse(value || "[]"); return Array.isArray(parsed) ? parsed : []; } catch { return []; } }
function isImageAsset(asset: Media) { return asset.contentType.startsWith("image/"); }
function isVideoAsset(asset: Media) { return asset.contentType.startsWith("video/"); }
type CarouselDraft = { key: string; type: "product" | "article" | "custom"; display?: "card" | "banner" | "tag"; productSlug?: string; articleSlug?: string; eyebrow?: string; title?: string; description?: string; imageUrl?: string; href?: string };
type PrincipleDraft = { key: string; title: string; description?: string };

function parseCarousel(value?: string): CarouselDraft[] {
  try {
    const parsed = JSON.parse(value || "[]");
    return Array.isArray(parsed) ? parsed.map((item, index) => ({ ...item, key: `slide-${Date.now()}-${index}` })) : [];
  } catch { return []; }
}
function parsePrinciples(site: SiteContent): PrincipleDraft[] {
  try { const parsed = JSON.parse(site.companyPrinciplesJson || ""); if (Array.isArray(parsed)) return parsed.map((item, index) => ({ ...item, key: `principle-${Date.now()}-${index}` })); }
  catch { /* fall through to legacy fields */ }
  return [[site.principleOneTitle,site.principleOneDescription],[site.principleTwoTitle,site.principleTwoDescription],[site.principleThreeTitle,site.principleThreeDescription]].filter(item => item[0]).map(([title,description],index) => ({ key:`principle-legacy-${index}`,title:title||"",description }));
}

function MediaLibrary({ label, assets, selected, multiple, onChange, onClose }: {
  label: string; assets: Media[]; selected: Media[]; multiple: boolean;
  onChange: (next: Media[]) => void; onClose: () => void;
}) {
  const dialog = useRef<HTMLDialogElement>(null);
  const [draft, setDraft] = useState(selected);
  const [query, setQuery] = useState("");
  useEffect(() => { dialog.current?.showModal(); }, []);

  const term = query.trim().toLowerCase();
  const visible = assets.filter(asset => [asset.title, asset.fileName].some(name => name?.toLowerCase().includes(term)));
  const chosen = new Map(draft.map((item, index) => [item.id, index + 1]));
  const allSelected = visible.length > 0 && visible.every(item => chosen.has(item.id));
  function toggleAll() {
    const ids = new Set(visible.map(item => item.id));
    setDraft(allSelected ? draft.filter(item => !ids.has(item.id)) : [...draft, ...visible.filter(item => !chosen.has(item.id))]);
  }

  return <dialog className="media-library" ref={dialog} aria-label={`媒体库 · ${label}`} onClose={onClose}
    onKeyDown={event => { if (event.key === "Enter" && event.target instanceof HTMLInputElement) event.preventDefault(); }}>
    <div className="library-heading">
      <strong>媒体库</strong><span>{label}</span>
      <button type="button" aria-label="关闭媒体库" onClick={() => dialog.current?.close()}><X size={20}/></button>
    </div>
    <div className="library-tools">
      <input type="search" placeholder="搜索标题或文件名" aria-label="搜索媒体" value={query} onChange={event => setQuery(event.target.value)}/>
      {multiple && <button type="button" className="admin-secondary" disabled={!visible.length} onClick={toggleAll}>
        {allSelected ? "取消全选" : term ? "全选结果" : "全选"}
      </button>}
    </div>
    <div className="library-grid">
      {!visible.length && <p>{term ? "没有匹配的资源" : "暂无可选资源"}</p>}
      {visible.map(asset => {
        const name = asset.title || asset.fileName;
        const order = chosen.get(asset.id);
        return <button type="button" key={asset.id} title={name} aria-pressed={!!order}
          onClick={() => setDraft(order ? draft.filter(item => item.id !== asset.id) : multiple ? [...draft, asset] : [asset])}>
          <img src={asset.url} loading="lazy" alt=""/>
          <span>{name}</span>
          {order && <b aria-hidden>{multiple ? order : <Check size={15}/>}</b>}
        </button>;
      })}
    </div>
    <div className="library-footer">
      <span aria-live="polite">已选 {draft.length} 项</span>
      <button type="button" className="admin-secondary" onClick={() => dialog.current?.close()}>取消</button>
      <button type="button" className="admin-primary" onClick={() => { onChange(draft); dialog.current?.close(); }}>确认选择</button>
    </div>
  </dialog>;
}

function AssetPicker({ label, assets, selected, multiple = false, accept = "image/jpeg,image/png,image/gif,image/webp", onChange, onUpload, onBusyChange }: { label: string; assets: Media[]; selected: Media[]; multiple?: boolean; accept?: string; onChange: (next: Media[]) => void; onUpload: (file: File) => Promise<Media | undefined>; onBusyChange?: (busy: boolean) => void }) {
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [dragging, setDragging] = useState(false);
  const toggle = (asset: Media) => {
    if (multiple) onChange(selected.some(item => item.id === asset.id) ? selected.filter(item => item.id !== asset.id) : [...selected, asset]);
    else onChange(selected[0]?.id === asset.id ? [] : [asset]);
  };
  const acceptsFile = (file: File) => accept.split(",").some(rule => {
    const value = rule.trim().toLowerCase();
    return value.endsWith("/*") ? file.type.toLowerCase().startsWith(value.slice(0, -1)) : value.startsWith(".") ? file.name.toLowerCase().endsWith(value) : file.type.toLowerCase() === value;
  });
  const uploadFiles = async (files: File[]) => {
    const valid = files.filter(acceptsFile);
    if (!valid.length || busy) return;
    setBusy(true); onBusyChange?.(true);
    try {
      const uploaded: Media[] = [];
      for (const file of (multiple ? valid : valid.slice(0, 1))) { const asset = await onUpload(file); if (asset) uploaded.push(asset); }
      if (!uploaded.length) return;
      if (multiple) onChange([...selected, ...uploaded].filter((asset, index, items) => items.findIndex(item => item.id === asset.id) === index));
      else onChange([uploaded[0]]);
    } finally { setBusy(false); onBusyChange?.(false); }
  };
  const preview = (asset: Media) => isImageAsset(asset) ? <img src={asset.url} alt=""/> : <span className="asset-file-icon"><FileArchive size={20}/></span>;
  return <div className={`asset-field ${multiple ? "is-multiple" : "is-single"}`}><div className="asset-field-head"><label>{label}</label><div className="asset-field-actions"><label className={`asset-direct-upload ${busy ? "is-busy" : ""}`}><Upload size={14}/>{busy ? "上传中" : "选择文件"}<input type="file" aria-label={`上传${label}`} accept={accept} disabled={busy} multiple={multiple} onChange={event => { const files = Array.from(event.target.files || []); event.target.value = ""; uploadFiles(files); }}/></label><button type="button" className="asset-select-button" aria-haspopup="dialog" disabled={busy} onClick={() => setOpen(true)}>媒体库</button></div></div><div className={`asset-selected asset-dropzone ${selected.length ? "has-selection" : ""} ${dragging ? "is-dragging" : ""} ${busy ? "is-uploading" : ""}`} onDragEnter={event => { event.preventDefault(); setDragging(true); }} onDragOver={event => { event.preventDefault(); event.dataTransfer.dropEffect = "copy"; setDragging(true); }} onDragLeave={event => { if (!event.currentTarget.contains(event.relatedTarget as Node | null)) setDragging(false); }} onDrop={event => { event.preventDefault(); setDragging(false); uploadFiles(Array.from(event.dataTransfer.files)); }}>{selected.length ? <>{selected.map(asset => <div className="asset-chip" key={asset.id}>{preview(asset)}<span title={asset.title || asset.fileName}>{asset.title || asset.fileName}</span><button type="button" onClick={() => toggle(asset)} aria-label={`移除${asset.title || asset.fileName}`} title="移除"><X size={15}/></button></div>)}{multiple && <span className="asset-drop-hint"><Upload size={18}/><span>{busy ? "正在上传…" : "拖入更多文件"}</span></span>}</> : <span className="asset-empty"><Upload size={20}/><b>{busy ? "正在上传…" : `拖拽${multiple ? "文件" : "一个文件"}到这里`}</b></span>}</div>
    {open && <MediaLibrary label={label} assets={assets} selected={selected} multiple={multiple} onChange={onChange} onClose={() => setOpen(false)}/>}
  </div>;
}

function HomeContentEditor({ site, products, posts, media, onUpload, onSave }: { site: SiteContent; products: Product[]; posts: Article[]; media: Media[]; onUpload: (file: File) => Promise<Media | undefined>; onSave: (value: SiteContent) => Promise<void> }) {
  const [slides, setSlides] = useState<CarouselDraft[]>(() => parseCarousel(site.heroCarouselJson));
  const [principles, setPrinciples] = useState<PrincipleDraft[]>(() => parsePrinciples(site));
  const [saving, setSaving] = useState(false);
  const [dirty, setDirty] = useState(false);
  const [saveError, setSaveError] = useState("");
  const [justSaved, setJustSaved] = useState(false);
  const imageMedia = media.filter(isImageAsset);
  const updateSlide = (key: string, patch: Partial<CarouselDraft>) => { setDirty(true); setSlides(items => items.map(item => item.key === key ? { ...item, ...patch } : item)); };
  const moveSlide = (index: number, offset: number) => { setDirty(true); setSlides(items => { const target = index + offset; return target < 0 || target >= items.length ? items : arrayMove(items, index, target); }); };
  return <form id="home-content-form" className="home-content-editor" onChange={() => { setDirty(true); setSaveError(""); setJustSaved(false); }} onSubmit={async event => {
    event.preventDefault(); if (saving) return; setSaving(true); setSaveError(""); setJustSaved(false);
    const fields = Object.fromEntries(new FormData(event.currentTarget));
    const cleanSlides = slides.map(({ key, ...slide }) => slide);
    const cleanPrinciples = principles.map(({ key, ...item }) => item).filter(item => item.title.trim());
    try { await onSave({ ...site, ...fields, heroCarouselJson: JSON.stringify(cleanSlides), companyPrinciplesJson: JSON.stringify(cleanPrinciples) } as SiteContent); setDirty(false); setJustSaved(true); }
    catch (error) { setSaveError((error as Error).message || "保存失败，请检查网络后重试。"); }
    finally { setSaving(false); }
  }}>
    <AdminSaveActions form="home-content-form" className="content-savebar" saving={saving} disabled={!dirty} error={saveError} status={saveError?"保存失败":dirty?"未保存":justSaved?"已保存":undefined}/>
    <section className="content-workspace admin-card"><header><div><h3><AdminHint text="说明与主张均可留空，留空后前台隐藏。">品牌主张与首页轮播</AdminHint></h3></div></header><div className="content-copy-grid"><label><AdminHint text="没有有效轮播时展示推荐产品。关闭后隐藏推荐横幅，手动添加的轮播仍会显示。">默认推荐产品</AdminHint><select name="featuredProductSlug" defaultValue={site.featuredProductSlug || ""}><option value="">按产品排序自动选择</option><option value={FEATURED_PRODUCT_DISABLED}>关闭默认推荐</option>{products.filter(product => product.status === "PUBLISHED").map(product => <option key={product.id} value={product.slug}>{product.name}</option>)}</select></label><label><AdminHint text="显示在首页品牌名称下方，留空隐藏。">首屏主张</AdminHint><input name="heroTitle" defaultValue={site.heroTitle} placeholder="留空不显示"/></label><label>首屏说明<textarea placeholder="留空不显示" name="heroDescription" defaultValue={site.heroDescription}/></label></div>
      <div className="carousel-editor"><div className="carousel-editor-head"><div><b><AdminHint text="按顺序展示。没有有效轮播且已关闭默认推荐时，首页不显示横幅。">轮播内容</AdminHint></b></div><button type="button" className="admin-secondary" onClick={() => { setDirty(true); setSlides(items => [...items, { key: `slide-${Date.now()}`, type: "custom", display: "card", title: "" }]); }}><Plus size={15}/>新增一张</button></div>
        {slides.length === 0 ? <div className="carousel-empty"><ImageIcon size={22}/><b>未设置轮播</b></div> : <div className="carousel-card-list">{slides.map((slide, index) => {
          const selectedMedia = imageMedia.find(item => item.url === slide.imageUrl);
          return <article className="carousel-edit-card" key={slide.key}><div className="carousel-card-order"><GripVertical size={16}/><span>{index + 1}</span><button type="button" disabled={index === 0} onClick={() => moveSlide(index, -1)} aria-label="上移"><ChevronUp size={15}/></button><button type="button" disabled={index === slides.length - 1} onClick={() => moveSlide(index, 1)} aria-label="下移"><ChevronDown size={15}/></button></div><div className="carousel-card-body"><div className="carousel-card-heading"><div><label>内容类型<select value={slide.type} onChange={event => updateSlide(slide.key, { type: event.target.value as CarouselDraft["type"], productSlug: undefined, articleSlug: undefined })}><option value="product">产品</option><option value="article">新闻</option><option value="custom">自定义内容</option></select></label><label>展示形态<select value={slide.display || "card"} onChange={event => updateSlide(slide.key, { display: event.target.value as CarouselDraft["display"] })}><option value="card">图片卡片</option><option value="banner">横向横幅</option><option value="tag">轻量标签</option></select></label></div><button type="button" className="danger" onClick={() => { setDirty(true); setSlides(items => items.filter(item => item.key !== slide.key)); }}><Trash2 size={15}/>删除</button></div>
            {slide.type === "product" && <label>关联产品<select value={slide.productSlug || ""} onChange={event => { const product = products.find(item => item.slug === event.target.value); updateSlide(slide.key, { productSlug: event.target.value, title: product?.name || slide.title, description: product?.tagline || slide.description, imageUrl: product ? getProductCoverUrl(product) || slide.imageUrl : slide.imageUrl, href: product ? `/product/${product.slug}` : slide.href }); }}><option value="">请选择已发布产品</option>{products.filter(product => product.status === "PUBLISHED").map(product => <option value={product.slug} key={product.id}>{product.name}</option>)}</select></label>}
            {slide.type === "article" && <label>关联新闻<select value={slide.articleSlug || ""} onChange={event => { const article = posts.find(item => item.slug === event.target.value); updateSlide(slide.key, { articleSlug: event.target.value, title: article?.title || slide.title, description: article?.excerpt || slide.description, imageUrl: article?.coverUrl || slide.imageUrl, href: article ? `/news/${article.slug}` : slide.href }); }}><option value="">请选择已发布新闻</option>{posts.filter(article => article.status === "PUBLISHED").map(article => <option value={article.slug} key={article.id}>{article.title}</option>)}</select></label>}
            <div className="carousel-field-grid"><label>短标签<input value={slide.eyebrow || ""} onChange={event => updateSlide(slide.key, { eyebrow: event.target.value })} placeholder="例如：产品更新"/></label><label>标题<input value={slide.title || ""} onChange={event => updateSlide(slide.key, { title: event.target.value })}/></label><label className="field-wide">说明<textarea value={slide.description || ""} onChange={event => updateSlide(slide.key, { description: event.target.value })}/></label><label className="field-wide">跳转地址<input value={slide.href || ""} onChange={event => updateSlide(slide.key, { href: event.target.value })} placeholder="可留空"/></label></div>
            <AssetPicker label="轮播图片" assets={imageMedia} selected={selectedMedia ? [selectedMedia] : []} onChange={items => updateSlide(slide.key, { imageUrl: items[0]?.url || "" })} onUpload={onUpload}/>
          </div></article>;
        })}</div>}
      </div>
    </section>
    <section className="content-workspace admin-card"><header><div><h3><AdminHint text="只编辑栏目标题；具体内容在产品管理和博客管理中维护。">产品与动态</AdminHint></h3></div></header><div className="content-copy-grid"><label>产品区标题<input name="productsHeading" defaultValue={site.productsHeading}/></label><label>产品区说明<textarea name="productsIntro" defaultValue={site.productsIntro}/></label><label>动态区标题<input name="journalHeading" defaultValue={site.journalHeading}/></label></div></section>
    <section className="content-workspace admin-card"><header><div><h3><AdminHint text="成立时间和地点等背景信息应在独立公司页面维护。">公司主张与原则</AdminHint></h3></div></header><div className="content-copy-grid"><label>公司主张<input name="companyHeading" defaultValue={site.companyHeading}/></label><label>公司介绍<textarea name="companyDescription" defaultValue={site.companyDescription}/></label></div><div className="principles-editor"><div className="carousel-editor-head"><div><b><AdminHint text="前台按此顺序显示，空标题不保存。">公司原则</AdminHint></b></div><button type="button" className="admin-secondary" onClick={() => { setDirty(true); setPrinciples(items => [...items,{key:`principle-${Date.now()}`,title:"",description:""}]); }}><Plus size={15}/>新增原则</button></div>{principles.length ? <div className="principle-card-list">{principles.map((item,index) => <article className="principle-edit-card" key={item.key}><div className="carousel-card-order"><GripVertical size={16}/><span>{index+1}</span><button type="button" disabled={index===0} onClick={()=>{setDirty(true);setPrinciples(items=>arrayMove(items,index,index-1))}} aria-label="上移"><ChevronUp size={15}/></button><button type="button" disabled={index===principles.length-1} onClick={()=>{setDirty(true);setPrinciples(items=>arrayMove(items,index,index+1))}} aria-label="下移"><ChevronDown size={15}/></button></div><div className="principle-edit-fields"><label>原则名称<input value={item.title} onChange={event=>{setDirty(true);setPrinciples(items=>items.map(value=>value.key===item.key?{...value,title:event.target.value}:value))}}/></label><label>简短说明<textarea value={item.description||""} onChange={event=>{setDirty(true);setPrinciples(items=>items.map(value=>value.key===item.key?{...value,description:event.target.value}:value))}}/></label><button type="button" className="danger" onClick={()=>{setDirty(true);setPrinciples(items=>items.filter(value=>value.key!==item.key))}} aria-label="删除原则"><Trash2 size={15}/></button></div></article>)}</div>:<div className="carousel-empty"><MessageSquare size={21}/><b>未设置公司原则</b></div>}</div></section>
  </form>;
}

type MediaFormats = { downloadExtensions: string[]; imageExtensions: string[]; videoExtensions: string[] };
type ProductActionDraft = ProductAction & { key: string };
function SortableProductAction({ action, clicks, index, files, downloadExtensions, busy, onChange, onDelete, onUpload }: { action: ProductActionDraft; clicks: number; index: number; files: Media[]; downloadExtensions: string[]; busy: boolean; onChange: (patch: Partial<ProductAction>) => void; onDelete: () => void; onUpload: (file: File) => Promise<void> }) {
  const { attributes, listeners, setNodeRef, setActivatorNodeRef, transform, transition, isDragging } = useSortable({ id: action.key, disabled: busy });
  const [picking, setPicking] = useState(false);
  const [fileDragging, setFileDragging] = useState(false);
  const [fileError, setFileError] = useState("");
  const uploadPending = useRef(false);
  const uploadFiles = async (selected: File[]) => {
    if(busy || uploadPending.current || !selected.length)return;
    setFileError("");
    if(selected.length !== 1){setFileError("一次上传一个文件，请重新选择。");return;}
    if(!downloadExtensions.some(ext => selected[0].name.toLowerCase().endsWith(ext))){setFileError(`不支持此格式。可上传：${downloadExtensions.join("、")}`);return;}
    uploadPending.current=true;
    try{await onUpload(selected[0]);}finally{uploadPending.current=false;}
  };
  return <div ref={setNodeRef} style={{ transform: CSS.Transform.toString(transform), transition }} className={`product-action-row${isDragging ? " is-dragging" : ""}`}>
    <button type="button" ref={setActivatorNodeRef} className="product-action-grip" {...attributes} {...listeners} disabled={busy} aria-label={`拖拽排序按钮 ${index+1}`} title="拖拽排序；也可按空格和方向键"><GripVertical size={16}/></button>
    <input className="product-action-title" aria-label={`按钮 ${index+1} 标题`} required maxLength={80} value={action.label} onChange={event => onChange({label:event.target.value})}/>
    <div className="product-action-link"><input aria-label={`按钮 ${index+1} 链接`} maxLength={2048} value={action.url} placeholder="留空不显示" onChange={event => onChange({url:event.target.value})}/><button type="button" disabled={busy} aria-label={`选择按钮 ${index+1} 的文件`} aria-expanded={picking} onClick={() => setPicking(open => !open)} title="上传或选择文件"><FileArchive size={16}/></button></div>
    <button type="button" className="product-action-delete danger" disabled={busy} onClick={onDelete} aria-label={`删除按钮 ${index+1}`} title="删除"><Trash2 size={16}/></button>
    {action.actionId && <small style={{gridColumn:"2 / -1"}}>{clicks.toLocaleString()} 次点击</small>}
    {picking && <div className={`product-action-picker${fileDragging ? " is-file-dragging" : ""}${busy ? " is-uploading" : ""}`} aria-busy={busy}
      onDragEnter={event => {if(!event.dataTransfer.types.includes("Files"))return;event.preventDefault();event.stopPropagation();if(!busy)setFileDragging(true);}}
      onDragOver={event => {if(!event.dataTransfer.types.includes("Files"))return;event.preventDefault();event.stopPropagation();event.dataTransfer.dropEffect=busy?"none":"copy";}}
      onDragLeave={event => {event.preventDefault();if(!event.currentTarget.contains(event.relatedTarget as Node | null))setFileDragging(false);}}
      onDrop={event => {event.preventDefault();event.stopPropagation();setFileDragging(false);void uploadFiles(Array.from(event.dataTransfer.files));}}>
      <div className="product-action-drop-hint"><Upload size={16}/><span>{busy ? "正在上传…" : fileDragging ? "松开上传并填入链接" : "拖入安装包，或选择已有文件"}</span></div><label>已有文件<select aria-label="已有文件" disabled={busy || files.length === 0} value={files.some(file => file.url === action.url) ? action.url : ""} onChange={event => {if(event.target.value){onChange({url:event.target.value,type:"DOWNLOAD"});setPicking(false);}}}><option value="" disabled>{files.length ? "请选择已有文件" : "暂无可选文件"}</option>{files.map(file => <option key={file.id} value={file.url}>{file.title && file.title !== file.fileName ? `${file.title} · ${file.fileName}` : file.fileName}</option>)}</select>{files.length === 0 && <small className="product-action-empty" role="status">媒体库尚无安装包或下载文件，请先上传。</small>}</label><label className="admin-secondary product-action-upload">{busy ? "上传中…" : "上传文件"}<input type="file" aria-label={`上传按钮 ${index+1} 的文件`} disabled={busy} accept={downloadExtensions.join(",")} onChange={event => {const input=event.currentTarget;const selected=Array.from(input.files || []);input.value="";void uploadFiles(selected);}}/></label><button type="button" onClick={() => setPicking(false)} aria-label="收起文件选择" disabled={busy}><X size={16}/></button>{fileError && <small className="product-action-file-error" role="alert">{fileError}</small>}</div>}
  </div>;
}

function ProductEditor({ item, media, downloadExtensions, onUploadMedia, onClose, onSave }: { item: (Product & { status?: string; sortOrder?: number }) | null | undefined; media: Media[]; downloadExtensions: string[]; onUploadMedia: (file: File) => Promise<Media | undefined>; onClose: () => void; onSave: (value: Record<string, unknown>) => Promise<void> }) {
  const value = item || {} as Product;
  const fields = value as unknown as Record<string, unknown>;
  const text = (key: string) => String(fields[key] || "");
  const initialAssets = parseProductMedia(value.mediaJson);
  const [iconUrl, setIconUrl] = useState(value.iconUrl || "");
  const [iconUploading, setIconUploading] = useState(false);
  const [cover, setCover] = useState<Media[]>(() => { const found = value.coverUrl ? media.find(asset => asset.url === value.coverUrl) : undefined; return found ? [found] : []; });
  const [gallery, setGallery] = useState<Media[]>(() => initialAssets.map((asset: { id?: number }) => media.find(item => item.id === asset.id)).filter(Boolean) as Media[]);
  const [actions, setActions] = useState<ProductActionDraft[]>(() => (value.actions?.length ? value.actions : [{label:"下载安装包",url:"",type:"DOWNLOAD" as const},{label:"前往官网",url:"",type:"LINK" as const}]).map((action,index) => ({...action,key:`action-${index}`})));
  const nextAction = useRef(0);
  const actionSensors = useSensors(useSensor(PointerSensor,{activationConstraint:{distance:5}}),useSensor(KeyboardSensor,{coordinateGetter:sortableKeyboardCoordinates}));
  const [actionUploading, setActionUploading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState("");
  const updateAction = (key: string, patch: Partial<ProductAction>) => setActions(items => items.map(action => action.key === key ? {...action,...patch} : action));
  const dragAction = ({active,over}: DragEndEvent) => {if(over && active.id !== over.id)setActions(items => arrayMove(items,items.findIndex(action => action.key===active.id),items.findIndex(action => action.key===over.id)));};
  const imageMedia = media.filter(isImageAsset);
  const fileMedia = media.filter(asset => !isImageAsset(asset) && !isVideoAsset(asset));
  return <div className="drawer-backdrop" onClick={event => { if (!saving && event.target === event.currentTarget) onClose(); }}><Glass variant="hero" className="admin-drawer product-editor-drawer" onClick={event => event.stopPropagation()}>
    <header className="product-editor-header"><div><h2>{item ? `编辑 ${value.name}` : "新建产品"}</h2></div><div className="product-editor-actions"><button className="admin-secondary" type="button" onClick={onClose} disabled={saving}>取消</button><button className="admin-primary" type="submit" form="product-editor-form" disabled={saving || iconUploading || actionUploading}><Save size={15}/>{saving ? "发布中…" : "发布"}</button><button className="editor-close" type="button" onClick={onClose} aria-label="关闭编辑器" disabled={saving}><X size={19}/></button></div></header>
    <form id="product-editor-form" className="product-editor-form" onSubmit={async event => { event.preventDefault(); if (saving) return; setSaving(true); setSaveError(""); const form = Object.fromEntries(new FormData(event.currentTarget)); const assets = gallery.map((asset, index) => ({ id: asset.id, url: asset.url, title: asset.title, altText: asset.altText, sortOrder: index })); const files = actions.filter(action => action.type === "DOWNLOAD" && action.url.trim()).map((action,index) => { const original = parseProductMedia(value.downloadJson).find((asset: { url?: string }) => asset.url === action.url) || {}; const asset = media.find(asset => asset.url === action.url); return {...original, ...(asset ? {id:asset.id,fileName:asset.fileName,contentType:asset.contentType,sizeBytes:asset.sizeBytes,sha256:asset.sha256} : {}), url:action.url,title:action.label,...(action.channel ? {channel:action.channel} : {}),sortOrder:index}; }); try { await onSave({ ...form, actions:actions.map(({key,...action}) => action), iconUrl, coverUrl: cover[0]?.url || "", mediaJson: JSON.stringify(assets), downloadJson: JSON.stringify(files), downloadUrl: (files[0]?.url || "").length <= 512 ? files[0]?.url || "" : "", sortOrder: Number(form.sortOrder || 0), accentColor: text("accentColor") || "#7B61FF" }); } catch (error) { setSaveError((error as Error).message || "保存失败，请重试。"); setSaving(false); } }}>
      {saveError && <p className="editor-save-error" role="alert">{saveError}</p>}
      <div className="drawer-fields product-editor-fields">
        <section className="product-editor-section"><header><div><b><AdminHint text="用于首页产品卡片、产品目录和搜索结果。">基础信息</AdminHint></b></div></header><div className="product-field-grid"><label>产品名称<input name="name" required defaultValue={value.name || ""}/></label><label><AdminHint text="小写字母、数字和连字符，创建后不可修改。">页面地址</AdminHint><input name="slug" required readOnly={Boolean(item)} pattern="[a-z0-9]+(-[a-z0-9]+)*" maxLength={80} defaultValue={value.slug || ""}/></label>
          <div className="field-wide product-id-order">
            <label><AdminHint text="关联业务 API 的应用标识，不在官网公开。">APP ID</AdminHint><input name="appId" defaultValue={value.appId || ""} autoComplete="off" spellCheck={false}/></label>
            <label>展示顺序<input name="sortOrder" type="number" defaultValue={item?.sortOrder || 0}/></label>
          </div>
          <label className="field-wide">一句话定位<input name="tagline" defaultValue={value.tagline || ""}/></label><label className="field-wide">产品摘要<textarea name="summary" defaultValue={value.summary || ""}/></label></div></section>
        <section className="product-editor-section"><header><div><b><AdminHint text="封面可选；留空时使用画廊第一张。">产品媒体</AdminHint></b></div></header><div className="product-asset-stack"><div className="product-icon-field" title="建议使用方形透明图片。支持静态 SVG 和 CSS、SMIL 动画，不支持脚本和外部资源。"><AssetPicker label="产品图标" accept="image/jpeg,image/png,image/gif,image/webp,image/svg+xml,.svg" assets={imageMedia} selected={iconUrl ? [imageMedia.find(asset => asset.url === iconUrl) || { id: 0, url: iconUrl, fileName: "当前图标", contentType: "image/png", sizeBytes: 0 }] : []} onChange={next => setIconUrl(next[0]?.url || "")} onBusyChange={setIconUploading} onUpload={onUploadMedia}/></div><AssetPicker label="封面图片（可选）" assets={imageMedia} selected={cover} onChange={setCover} onUpload={async file => file.type.startsWith("image/") ? onUploadMedia(file) : undefined}/><AssetPicker label="产品图片画廊" assets={imageMedia} selected={gallery} multiple onChange={setGallery} onUpload={async file => file.type.startsWith("image/") ? onUploadMedia(file) : undefined}/></div></section>
        <section className="product-editor-section product-content-section"><header><div><b><AdminHint text="支持标题、图文、GIF、视频、列表、引用、链接和表格。">产品正文</AdminHint></b></div></header><RichTextEditor name="content" initialContent={value.content || ""} initialSource={value.contentSource} initialFormat={value.contentFormat} media={media.filter(asset => isImageAsset(asset) || isVideoAsset(asset))} onUpload={onUploadMedia}/></section>
        <section className="product-editor-section product-actions-editor"><header><div><b><AdminHint text="链接留空不显示；所有按钮均在新窗口打开。">产品按钮</AdminHint></b></div><button type="button" className="admin-secondary" disabled={actions.length >= 20 || actionUploading} onClick={() => setActions(items => [...items,{key:`new-action-${++nextAction.current}`,label:"新按钮",url:""}])}><Plus size={15}/>添加按钮</button></header>
          {actions.length > 0 && <div className="product-action-head" aria-hidden="true"><span/><span>标题</span><span>链接</span><span/></div>}
          <DndContext sensors={actionSensors} collisionDetection={closestCenter} onDragEnd={dragAction}><SortableContext items={actions.map(action => action.key)} strategy={verticalListSortingStrategy}><div className="product-action-list">{actions.map((action,index) => <SortableProductAction clicks={value.actionCounts?.[action.actionId || ""] ?? 0} key={action.key} action={action} index={index} files={fileMedia} downloadExtensions={downloadExtensions} busy={actionUploading} onChange={patch => updateAction(action.key,patch)} onDelete={() => setActions(items => items.filter(item => item.key!==action.key))} onUpload={async file => {setActionUploading(true);try{const uploaded=await onUploadMedia(file);if(uploaded)updateAction(action.key,{url:uploaded.url,type:"DOWNLOAD"});}finally{setActionUploading(false);}}}/>)}</div></SortableContext></DndContext>
          {!actions.length && <p className="product-action-empty">暂无按钮</p>}
        </section>
      </div>
    </form>
  </Glass></div>;
}

function ArticleEditor({ item, media, onUploadMedia, onClose, onSave }: { item: (Article & { status?: string }) | null | undefined; media: Media[]; onUploadMedia: (file: File) => Promise<Media | undefined>; onClose: () => void; onSave: (value: Record<string, unknown>) => Promise<void> }) {
  const value = item || {} as Article;
  const [saving,setSaving]=useState(false); const [saveError,setSaveError]=useState("");
  return <div className="drawer-backdrop" onClick={event=>{if(!saving&&event.target===event.currentTarget)onClose()}}><Glass variant="hero" liquid className="admin-drawer article-drawer" onClick={event => event.stopPropagation()}><header><div><h2>{item ? "编辑文章" : "撰写文章"}</h2></div><div className="product-editor-actions"><button className="admin-primary" type="submit" form="article-editor-form" disabled={saving} aria-busy={saving}><Save size={15}/>{saving?"发布中…":"发布"}</button><button type="button" onClick={onClose} aria-label="关闭编辑器" disabled={saving}><X size={20}/></button></div></header><form id="article-editor-form" onSubmit={async event=>{event.preventDefault();if(saving)return;setSaving(true);setSaveError("");try{await onSave(Object.fromEntries(new FormData(event.currentTarget)))}catch(error){setSaveError((error as Error).message||"保存失败，请重试。");setSaving(false)}}}><div className="drawer-fields article-fields">{saveError&&<p className="editor-save-error field-wide" role="alert">{saveError}</p>}<label>文章标题<input name="title" required defaultValue={value.title||""}/></label><label><AdminHint text="小写字母、数字和连字符，创建后不可修改。">页面地址</AdminHint><input name="slug" required pattern="[a-z0-9]+(-[a-z0-9]+)*" maxLength={80} disabled={Boolean(item)} defaultValue={value.slug||""}/>{item&&<input type="hidden" name="slug" value={value.slug}/>}</label><label>内容分类<input name="category" required defaultValue={value.category||"产品动态"}/></label><label>封面地址<input name="coverUrl" defaultValue={value.coverUrl||""} list="media-urls"/><datalist id="media-urls">{media.filter(isImageAsset).map(asset=><option value={asset.url} key={asset.id}>{asset.title||asset.fileName}</option>)}</datalist></label><label>文章摘要<textarea name="excerpt" defaultValue={value.excerpt||""}/></label><section className="product-editor-section product-content-section editor-content"><header><div><b><AdminHint text="支持富文本、图文、GIF 和视频。">正文内容</AdminHint></b></div></header><RichTextEditor name="content" initialContent={value.content || ""} initialSource={value.contentSource} initialFormat={value.contentFormat} media={media.filter(asset=>isImageAsset(asset)||isVideoAsset(asset))} onUpload={onUploadMedia}/></section><label>SEO 标题<input name="seoTitle" defaultValue={value.seoTitle||""}/></label><label>SEO 描述<textarea name="seoDescription" defaultValue={value.seoDescription||""}/></label></div></form></Glass></div>;
}

function PageEditor({ item, media, onUploadMedia, onClose, onSave }: { item: ContentPage | null | undefined; media: Media[]; onUploadMedia: (file: File) => Promise<Media | undefined>; onClose: () => void; onSave: (value: Record<string, unknown>) => Promise<void> }) {
  const value = item || {} as ContentPage;
  const [saving,setSaving]=useState(false); const [saveError,setSaveError]=useState("");
  return <div className="drawer-backdrop" onClick={event=>{if(!saving&&event.target===event.currentTarget)onClose()}}><Glass variant="hero" liquid className="admin-drawer article-drawer" onClick={event=>event.stopPropagation()}><header><div><h2>{item?`编辑 ${value.title}`:"新建独立页面"}</h2></div><div className="product-editor-actions"><button className="admin-primary" type="submit" form="page-editor-form" disabled={saving} aria-busy={saving}><Save size={15}/>{saving?"发布中…":"发布"}</button><button type="button" onClick={onClose} aria-label="关闭编辑器" disabled={saving}><X size={20}/></button></div></header><form id="page-editor-form" onSubmit={async event=>{event.preventDefault();if(saving)return;setSaving(true);setSaveError("");const form=Object.fromEntries(new FormData(event.currentTarget));try{await onSave({...form,sortOrder:Number(form.sortOrder||0)})}catch(error){setSaveError((error as Error).message||"保存失败，请重试。");setSaving(false)}}}><div className="drawer-fields article-fields">{saveError&&<p className="editor-save-error field-wide" role="alert">{saveError}</p>}<label>页面标题<input name="title" required defaultValue={value.title||""}/></label><label><AdminHint text="小写字母、数字和连字符，创建后不可修改。">页面地址</AdminHint><input name="slug" required pattern="[a-z0-9]+(-[a-z0-9]+)*" maxLength={80} disabled={Boolean(item)} defaultValue={value.slug||""}/>{item&&<input type="hidden" name="slug" value={value.slug}/>}</label><label className="field-wide">页面摘要<textarea name="excerpt" defaultValue={value.excerpt||""}/></label><label>封面地址<input name="coverUrl" defaultValue={value.coverUrl||""} list="page-media-urls"/><datalist id="page-media-urls">{media.filter(isImageAsset).map(asset=><option value={asset.url} key={asset.id}>{asset.title||asset.fileName}</option>)}</datalist></label><label>展示顺序<input name="sortOrder" type="number" defaultValue={value.sortOrder||0}/></label><section className="product-editor-section product-content-section editor-content"><header><div><b><AdminHint text="支持富文本、图文、GIF 和视频。">页面正文</AdminHint></b></div></header><RichTextEditor name="content" initialContent={value.content || ""} initialSource={value.contentSource} initialFormat={value.contentFormat} media={media.filter(asset=>isImageAsset(asset)||isVideoAsset(asset))} onUpload={onUploadMedia}/></section><label>SEO 标题<input name="seoTitle" defaultValue={value.seoTitle||""}/></label><label>SEO 描述<textarea name="seoDescription" defaultValue={value.seoDescription||""}/></label></div></form></Glass></div>;
}

function MediaEditor({ item, onClose, onSave }: { item: Media; onClose: () => void; onSave: (value: Record<string, unknown>) => Promise<void> }) {
  const [saving,setSaving]=useState(false); const [saveError,setSaveError]=useState("");
  return <div className="drawer-backdrop" onClick={event=>{if(!saving&&event.target===event.currentTarget)onClose()}}><Glass variant="hero" liquid className="admin-drawer media-drawer" onClick={event => event.stopPropagation()}><header><div><h2>编辑资源信息</h2></div><div className="product-editor-actions"><button className="admin-primary" type="submit" form="media-editor-form" disabled={saving} aria-busy={saving}><Save size={15}/>{saving?"保存中…":"保存"}</button><button type="button" onClick={onClose} aria-label="关闭编辑器" disabled={saving}><X size={20}/></button></div></header><div className="media-editor-preview">{isImageAsset(item)?<img src={item.url} alt={item.altText||item.title||"媒体预览"}/>:isVideoAsset(item)?<video src={item.url} controls preload="metadata"/>:<div className="media-file-preview"><FileArchive size={36}/><b>{item.fileName}</b></div>}</div><form id="media-editor-form" onSubmit={async event=>{event.preventDefault();if(saving)return;setSaving(true);setSaveError("");try{await onSave(Object.fromEntries(new FormData(event.currentTarget)))}catch(error){setSaveError((error as Error).message||"保存失败，请重试。");setSaving(false)}}}><div className="drawer-fields">{saveError&&<p className="editor-save-error field-wide" role="alert">{saveError}</p>}<label>标题<input name="title" defaultValue={item.title||""}/></label>{isImageAsset(item)&&<label>替代文本<input name="altText" defaultValue={item.altText||""}/></label>}<label>说明<textarea name="description" defaultValue={item.description||""}/></label><label>资源地址<div className="readonly-url"><input readOnly value={item.url}/><button type="button" onClick={()=>navigator.clipboard.writeText(location.origin+item.url)} title="复制地址"><Clipboard size={15}/></button></div></label></div></form></Glass></div>;
}

type AdminAccess = { role: string; permissions: string[] };
function visibleTabs(rights: string[]) {
  return nav.filter(([tab]) => {
    if (tab === "dashboard") return ["products","articles","pages","media","leads","content"].every(m => rights.includes(m+".read"));
    const module = tab === "settings" ? "site" : tab === "posts" ? "articles" : tab;
    return rights.includes(module+".read") || rights.includes(module+".create");
  });
}

// Old bookmarks have a fragment on the root URL. Normalize them after checking permissions.
function readAdminTab(tabs: typeof nav): Tab {
  const { pathname, search, hash } = window.location;
  const requested = pathname.replace(/\/$/, "") === "/admin"
    ? hash.slice(1)
    : pathname.split("/")[2];
  const key = tabs.find(([id]) => id === requested)?.[0] ?? tabs[0][0];
  const canonical = "/admin/" + key;
  if (pathname !== canonical || hash) {
    window.history.replaceState(null, "", canonical + search);
  }
  return key;
}

function Login({ onLogin }: { onLogin: (token: string) => void }) {
  const [error,setError]=useState("");
  return <main className="admin-login"><Glass variant="hero" className="login-glass"><div className="login-brand"><b><img src="/brand/favicon.png" alt="" /></b>官网后台</div><h1>后台登录</h1><form onSubmit={async event => { event.preventDefault(); setError(""); const data=Object.fromEntries(new FormData(event.currentTarget)); try { const result=await request<AdminAccess & {token:string;defaultPasswordWarning:boolean}>("/admin/api/auth/login","",{method:"POST",body:JSON.stringify(data)}); if(result.role==="BACKEND_ADMIN") throw new Error("后台管理员请前往 /console/ 登录"); if(!visibleTabs(result.permissions).length) throw new Error("尚未分配官网查看或新建权限，请联系超级管理员"); if(result.defaultPasswordWarning) window.alert("安全警告：当前账号仍使用初始密码，请立即前往 /console/ 的「管理员」页面修改密码。"); localStorage.setItem("websiteAdminToken",result.token); onLogin(result.token); } catch(e){setError((e as Error).message)} }}><label>管理员账号<input name="username" defaultValue="admin" autoComplete="username"/></label><label>登录密码<input name="password" type="password" autoComplete="current-password"/></label><button className="admin-primary" type="submit">验证并进入 <ChevronRight size={16}/></button><span className="login-error">{error}</span></form></Glass></main>;
}

export function AdminConsole() {
  const [token,setToken]=useState(""); const [tab,setActiveTab]=useState<Tab>("dashboard"); const [products,setProducts]=useState<(Product & {status?:string;sortOrder?:number;updatedAt?:string})[]>([]); const [posts,setPosts]=useState<(Article & {status?:string})[]>([]); const [pages,setPages]=useState<ContentPage[]>([]); const [media,setMedia]=useState<Media[]>([]); const [formats,setFormats]=useState<MediaFormats>({downloadExtensions:[],imageExtensions:[],videoExtensions:[]}); const [leads,setLeads]=useState<Lead[]>([]); const [site,setSite]=useState<SiteContent | null>(null); const [editing,setEditing]=useState<(Product & {status?:string;sortOrder?:number}) | null | undefined>(undefined); const [editingPost,setEditingPost]=useState<(Article & {status?:string}) | null | undefined>(undefined); const [editingPage,setEditingPage]=useState<ContentPage | null | undefined>(undefined); const [editingMedia,setEditingMedia]=useState<Media | undefined>(undefined); const [toast,setToast]=useState(""); const [toastTone,setToastTone]=useState<"success"|"error">("success"); const [menu,setMenu]=useState(false); const [uploading,setUploading]=useState(false); const [pendingStatus,setPendingStatus]=useState(""); const sensors=useSensors(useSensor(PointerSensor));
  const notify=(message:string,tone:"success"|"error"="success")=>{setToastTone(tone);setToast(message);setTimeout(()=>setToast(""),2600)};
  const [rights, setRights] = useState<string[]>([]);
  const allowed = (key:string) => rights.includes(key);
  function setTab(key: Tab) {
    if (key === tab || !visibleTabs(rights).some(([id]) => id === key)) return;
    window.history.pushState(null, "", "/admin/" + key + window.location.search);
    setActiveTab(key);
  }

  useEffect(() => {
    if (!token) return;
    const tabs = visibleTabs(rights);
    if (!tabs.length) return;
    function restoreTab() {
      const next = readAdminTab(tabs);
      setMenu(false);
      if (next === tab) return;
      setEditing(undefined);
      setEditingPost(undefined);
      setEditingPage(undefined);
      setEditingMedia(undefined);
      setActiveTab(next);
    }
    window.addEventListener("popstate", restoreTab);
    return () => window.removeEventListener("popstate", restoreTab);
  }, [token, rights, tab]);

  const load = async (value=token) => {
    const profile = await request<AdminAccess>("/admin/api/auth/me", value);
    const grants = profile.permissions;
    const tabs = visibleTabs(grants);
    if (profile.role === "BACKEND_ADMIN" || !tabs.length) throw new Error("该账号没有官网管理权限");
    const read = <T,>(path:string, empty:T) => grants.includes(path.split("/")[0]+".read")
      ? request<T>("/admin/api/website/"+path,value) : Promise.resolve(empty);
    const [p,a,g,m,l,s,f,home] = await Promise.all([
      read<typeof products>("products",[]),read<typeof posts>("articles",[]),read<ContentPage[]>("pages",[]),
      read<Media[]>("media",[]),read<Lead[]>("leads",[]),read<SiteContent|null>("site",null),
      read<MediaFormats>("media/formats",{downloadExtensions:[],imageExtensions:[],videoExtensions:[]}),
      read<SiteContent|null>("content",null)
    ]);
    setRights(grants);
    setActiveTab(readAdminTab(tabs));
    setProducts(p);setPosts(a);setPages(g);setMedia(m);setLeads(l);
    setSite(s||home ? {...s,...home} as SiteContent : null);
    setFormats(f);
  };
  useEffect(()=>{const saved=localStorage.getItem("websiteAdminToken")||"";if(saved){load(saved).then(()=>setToken(saved)).catch(()=>{localStorage.removeItem("websiteAdminToken");setToken("")})}},[]);
  useEffect(()=>{
    if(!menu)return;
    const desktop=window.matchMedia("(min-width: 981px)");
    const closeOnEscape=(event:KeyboardEvent)=>{if(event.key==="Escape")setMenu(false)};
    const closeOnDesktop=(event:MediaQueryListEvent)=>{if(event.matches)setMenu(false)};
    document.body.classList.add("admin-menu-open");
    window.addEventListener("keydown",closeOnEscape);
    desktop.addEventListener("change",closeOnDesktop);
    return()=>{document.body.classList.remove("admin-menu-open");window.removeEventListener("keydown",closeOnEscape);desktop.removeEventListener("change",closeOnDesktop)};
  },[menu]);
  useEffect(()=>{
    const open=editing!==undefined||editingPost!==undefined||editingPage!==undefined||editingMedia!==undefined;
    if(!open)return;
    const bodyOverflow=document.body.style.overflow;
    const htmlOverflow=document.documentElement.style.overflow;
    const bodyPadding=document.body.style.paddingRight;
    const scrollbarWidth=window.innerWidth-document.documentElement.clientWidth;
    document.documentElement.style.overflow="hidden";
    document.body.style.overflow="hidden";
    if(scrollbarWidth>0)document.body.style.paddingRight=`${scrollbarWidth}px`;
    return()=>{document.documentElement.style.overflow=htmlOverflow;document.body.style.overflow=bodyOverflow;document.body.style.paddingRight=bodyPadding};
  },[editing,editingPost,editingPage,editingMedia]);
  const published=products.filter(item=>item.status==="PUBLISHED").length; const activeLeads=leads.filter(item=>item.status!=="CLOSED").length;
  const refreshAfterSave=()=>{void load().catch(()=>notify("内容已保存，但列表刷新失败。"))};
  const saveProduct=async(payload:Record<string,unknown>)=>{const path=editing?.id?`/admin/api/website/products/${editing.id}`:"/admin/api/website/products";await request(path,token,{method:editing?.id?"PUT":"POST",body:JSON.stringify({...payload,publish:true})});setEditing(undefined);notify("产品已发布");refreshAfterSave()};
  const savePost=async(payload:Record<string,unknown>)=>{const path=editingPost?.id?`/admin/api/website/articles/${editingPost.id}`:"/admin/api/website/articles";await request(path,token,{method:editingPost?.id?"PUT":"POST",body:JSON.stringify({...payload,publish:true})});setEditingPost(undefined);notify("文章已发布");refreshAfterSave()};
  const savePage=async(payload:Record<string,unknown>)=>{const path=editingPage?.id?`/admin/api/website/pages/${editingPage.id}`:"/admin/api/website/pages";await request(path,token,{method:editingPage?.id?"PUT":"POST",body:JSON.stringify({...payload,publish:true})});setEditingPage(undefined);notify("页面已发布");refreshAfterSave()};
  const uploadMedia=async(file:File)=>{setUploading(true);try{const form=new FormData();form.append("file",file);form.append("title",file.name.replace(/\.[^.]+$/, ""));const uploaded=await request<Media>("/admin/api/website/media",token,{method:"POST",body:form});notify("文件已上传");await load();return uploaded}catch(error){notify((error as Error).message);return undefined}finally{setUploading(false)}};
  const saveMedia=async(payload:Record<string,unknown>)=>{if(!editingMedia)return;await request(`/admin/api/website/media/${editingMedia.id}`,token,{method:"PUT",body:JSON.stringify(payload)});setEditingMedia(undefined);notify("资源信息已保存");refreshAfterSave()};
  const removeMedia=async(item:Media)=>{if(!confirm(`确定删除“${item.title||item.fileName}”？使用该地址的页面将无法显示图片。`))return;await request(`/admin/api/website/media/${item.id}`,token,{method:"DELETE"});notify("图片已删除");load()};
  const remove=async(type:"products"|"articles"|"pages",id:number)=>{if(!confirm("确定删除这条内容？此操作不可撤销。"))return;await request(`/admin/api/website/${type}/${id}`,token,{method:"DELETE"});notify("内容已删除");load()};
  const status=async(type:"products"|"articles"|"pages",item:{id:number;status?:string})=>{const key=`${type}:${item.id}`;if(pendingStatus)return;setPendingStatus(key);try{await request(`/admin/api/website/${type}/${item.id}/status`,token,{method:"PATCH",body:JSON.stringify({status:item.status==="PUBLISHED"?"DRAFT":"PUBLISHED"})});await load();notify(item.status==="PUBLISHED"?"已撤回":"已发布")}catch(error){notify((error as Error).message||"状态更新失败，请重试。","error")}finally{setPendingStatus("")}};
  const orderingProducts = useRef(false);
  const dragEnd = async (event: DragEndEvent) => {
    if (orderingProducts.current || !event.over || event.active.id === event.over.id) return;
    const from = products.findIndex(item => item.id === event.active.id);
    const to = products.findIndex(item => item.id === event.over?.id);
    if (from < 0 || to < 0) return;
    const next = arrayMove(products, from, to).map((item, sortOrder) => ({ ...item, sortOrder }));
    orderingProducts.current = true;
    setProducts(next);
    try {
      await request("/admin/api/website/products/order", token, {
        method: "PATCH", body: JSON.stringify({ ids: next.map(item => item.id) })
      });
      notify("产品顺序已更新");
    } catch (error) {
      setProducts(current => current === next ? products : current);
      notify((error as Error).message || "排序失败，请刷新后重试。", "error");
    } finally {
      orderingProducts.current = false;
    }
  };
  if(!token)return <Login onLogin={value=>{load(value).then(()=>setToken(value)).catch(error=>{localStorage.removeItem("websiteAdminToken");window.alert(error.message)})}}/>;
  return <div className="admin-shell"><Glass id="admin-navigation" variant="nav" className={`admin-sidebar ${menu?"is-open":""}`}><a href="/" className="admin-brand"><b><img src="/brand/favicon.png" alt="" /></b><span>懒一夕</span></a><nav>{visibleTabs(rights).map(([key,label,Icon])=><button key={key} className={tab===key?"active":""} aria-current={tab===key?"page":undefined} onClick={()=>{setTab(key);setMenu(false)}}><Icon size={17}/>{label}{key==="leads"&&activeLeads>0?<i>{activeLeads}</i>:null}</button>)}</nav><div><a href="/" target="_blank"><ExternalLink size={15}/>预览官网</a><button onClick={()=>{localStorage.removeItem("websiteAdminToken");setToken("")}}><LogOut size={15}/>退出登录</button></div></Glass><button type="button" className={`admin-sidebar-scrim ${menu?"is-visible":""}`} aria-label="收起侧边导航" tabIndex={menu?0:-1} onClick={()=>setMenu(false)}/><main className="admin-main"><header className="admin-topbar"><button type="button" className="mobile-menu" aria-label={menu?"收起导航":"展开导航"} aria-controls="admin-navigation" aria-expanded={menu} onClick={()=>setMenu(!menu)}>{menu?<X size={20}/>:<Menu size={20}/>}</button><div><h1>{nav.find(item=>item[0]===tab)?.[1]}</h1></div><div className="admin-topbar-actions"><div id="admin-page-actions" style={{display:(tab==="content"&&!allowed("content.update"))||(tab==="settings"&&!allowed("site.update"))?"none":undefined}}/><a className="admin-preview-link" href="/" target="_blank" aria-label="预览官网" title="预览官网"><ExternalLink size={15}/>预览官网</a></div></header>
  {tab==="dashboard"&&<section className="admin-view studio-dashboard">
    <div className="dashboard-actions"><button disabled={!allowed("products.create")} className="admin-primary" onClick={()=>{setTab("products");setEditing(null)}}><Plus size={16}/>新建产品</button><button disabled={!allowed("articles.create")} className="admin-secondary" onClick={()=>{setTab("posts");setEditingPost(null)}}><Plus size={16}/>撰写文章</button></div>
    <div className="studio-dashboard-facts"><button onClick={()=>setTab("products")}><span>全部产品</span><strong>{products.length}</strong><small>{published} 项已发布</small></button><button onClick={()=>setTab("posts")}><span>文章</span><strong>{posts.length}</strong><small>{posts.filter(item=>item.status==="PUBLISHED").length} 篇已发布</small></button><button onClick={()=>setTab("leads")}><span>待跟进咨询</span><strong>{activeLeads}</strong><small>查看线索 <ChevronRight size={14}/></small></button></div>
    <WebsiteTraffic products={products} posts={posts} pages={pages} token={token} request={request}/>
    <section className="studio-recent"><header><h3>最近编辑的产品</h3><button onClick={()=>setTab("products")}>查看全部 <ArrowRight size={16}/></button></header><div>{[...products].sort((a,b)=>(b.updatedAt||"").localeCompare(a.updatedAt||"") || b.id-a.id).slice(0,5).map(item=><button key={item.id} onClick={()=>{setTab("products");allowed("products.update")&&setEditing(item)}}><span className="studio-recent-name">{item.name}</span><span className={item.status==="PUBLISHED"?"is-published":""}>{item.status==="PUBLISHED"?"已发布":"草稿"}</span><time>{String(item.updatedAt||"").replace("T"," ").slice(0,16)}</time><ArrowRight size={17}/></button>)}{products.length===0&&<p>暂无产品</p>}</div></section>
    <section className="studio-publishing"><header><h3>发布概况</h3><button onClick={()=>setTab("content")}>编辑首页 <ArrowRight size={16}/></button></header>{[["产品",published,products.length,"products"],["文章",posts.filter(item=>item.status==="PUBLISHED").length,posts.length,"posts"],["页面",pages.filter(item=>item.status==="PUBLISHED").length,pages.length,"pages"]].map(([label,live,total,target])=><button key={String(label)} onClick={()=>setTab(target as Tab)}><span>{label}</span><strong>{live}<small> / {total}</small></strong><ChevronRight size={17}/></button>)}</section>
    <section className="studio-work-queue"><header><div><h3>待发布</h3></div><button onClick={()=>setTab("products")}>管理产品 <ArrowRight size={16}/></button></header><div className="studio-queue-list">{products.filter(item=>item.status!=="PUBLISHED").slice(0,4).map(item=><button key={`product-${item.id}`} onClick={()=>{setTab("products");allowed("products.update")&&setEditing(item)}}><span className="studio-queue-type">产品</span><strong>{item.name}</strong><span>草稿</span><ArrowRight size={17}/></button>)}{posts.filter(item=>item.status!=="PUBLISHED").slice(0,3).map(item=><button key={`post-${item.id}`} onClick={()=>{setTab("posts");allowed("articles.update")&&setEditingPost(item)}}><span className="studio-queue-type">文章</span><strong>{item.title}</strong><span>草稿</span><ArrowRight size={17}/></button>)}{products.every(item=>item.status==="PUBLISHED")&&posts.every(item=>item.status==="PUBLISHED")&&<div className="studio-queue-empty"><Check size={18}/><span>暂无待发布内容</span></div>}</div></section>
  </section>}
  {tab==="products"&&<section className="admin-view"><div style={{display:allowed("products.create")?undefined:"none"}} className="view-toolbar"><button className="admin-primary" onClick={()=>setEditing(null)}><Plus size={16}/>新建产品</button></div><div className="admin-table products-table"><div className="admin-table-head"><span/><span/><span>产品</span><span>状态</span><span>更新时间</span><span>操作</span></div><DndContext sensors={sensors} onDragEnd={dragEnd}><SortableContext items={products.map(item=>item.id)} strategy={verticalListSortingStrategy}>{products.map(item=><SortableProduct canEdit={allowed("products.update")} canDelete={allowed("products.delete")} key={item.id} product={item} pending={pendingStatus===`products:${item.id}`} onEdit={()=>setEditing(item)} onStatus={()=>status("products",item)} onDelete={()=>remove("products",item.id)}/>)}</SortableContext></DndContext></div></section>}
  {tab==="posts"&&<section className="admin-view"><div style={{display:allowed("articles.create")?undefined:"none"}} className="view-toolbar"><button className="admin-primary" onClick={()=>setEditingPost(null)}><Plus size={16}/>撰写文章</button></div><div className="admin-table posts-table">{posts.length===0?<div className="admin-empty"><BookOpen/><b>还没有文章</b></div>:posts.map(item=>{const pending=pendingStatus===`articles:${item.id}`;return <div className="admin-row" key={item.id}><BookOpen size={18}/><div><b>{item.title}</b><small>{(item.viewCount ?? 0).toLocaleString()} 次浏览 · /{item.slug} · {item.category}</small></div><span className={`admin-status ${item.status==="PUBLISHED"?"is-live":""} ${pending?"is-changing":""}`}>{pending?"处理中":item.status==="PUBLISHED"?"已发布":"草稿"}</span><small>{String(item.publishedAt||item.updatedAt||"").slice(0,10)}</small><div className="row-buttons"><button hidden={!allowed("articles.update")} onClick={()=>setEditingPost(item)} title="编辑" disabled={pending}><Pencil size={15}/></button><button hidden={!allowed("articles.update")} onClick={()=>status("articles",item)} disabled={pending} aria-busy={pending}>{pending?"处理中…":item.status==="PUBLISHED"?"撤回":"发布"}</button><button hidden={!allowed("articles.delete")} className="danger" onClick={()=>remove("articles",item.id)} title="删除" disabled={pending}><Trash2 size={15}/></button></div></div>})}</div></section>}
  {tab==="pages"&&<section className="admin-view"><div style={{display:allowed("pages.create")?undefined:"none"}} className="view-toolbar"><button className="admin-primary" onClick={()=>setEditingPage(null)}><Plus size={16}/>新建页面</button></div><div className="admin-table posts-table">{pages.length===0?<div className="admin-empty"><BookOpen/><b>还没有独立页面</b></div>:pages.map(item=>{const pending=pendingStatus===`pages:${item.id}`;return <div className="admin-row" key={item.id}><BookOpen size={18}/><div><b>{item.title}</b><small>{(item.viewCount ?? 0).toLocaleString()} 次浏览 · /{item.slug}</small></div><span className={`admin-status ${item.status==="PUBLISHED"?"is-live":""} ${pending?"is-changing":""}`}>{pending?"处理中":item.status==="PUBLISHED"?"已发布":"草稿"}</span><small>{String(item.updatedAt||"").replace("T"," ").slice(0,16)}</small><div className="row-buttons"><button hidden={!allowed("pages.update")} onClick={()=>setEditingPage(item)} title="编辑" disabled={pending}><Pencil size={15}/></button><button hidden={!allowed("pages.update")} onClick={()=>status("pages",item)} disabled={pending} aria-busy={pending}>{pending?"处理中…":item.status==="PUBLISHED"?"撤回":"发布"}</button><button hidden={!allowed("pages.delete")} className="danger" onClick={()=>remove("pages",item.id)} title="删除" disabled={pending}><Trash2 size={15}/></button></div></div>})}</div></section>}
  {tab==="media"&&<section className="admin-view"><div style={{display:allowed("media.create")?undefined:"none"}} className="view-toolbar"><label className={`admin-primary upload-button ${uploading?"is-busy":""}`}><Upload size={16}/>{uploading?"正在上传":"上传资源"}<input type="file" accept={[...formats.imageExtensions,...formats.videoExtensions,...formats.downloadExtensions].join(",")} disabled={uploading} onChange={event=>{const file=event.target.files?.[0];if(file)uploadMedia(file);event.target.value=""}}/></label></div>{media.length===0?<div className="admin-card admin-empty media-empty"><ImageIcon/><b>暂无资源</b></div>:<div className="media-grid">{media.map(item=><article className="admin-card media-card" key={item.id}><button disabled={!allowed("media.update")} className="media-preview" onClick={()=>setEditingMedia(item)}>{isImageAsset(item)?<img src={item.url} alt={item.altText||item.title||item.fileName}/>:isVideoAsset(item)?<video src={item.url} muted preload="metadata"/>:<div className="media-file-preview"><FileArchive size={30}/><b>{item.fileName}</b></div>}<span><Pencil size={15}/>编辑信息</span></button><div><b>{item.title||item.fileName}</b><small>{(item.sizeBytes/1024/1024).toFixed(1)} MB · {item.contentType.replace("image/","").replace("video/","").toUpperCase()}</small><div><button onClick={async()=>{await navigator.clipboard.writeText(location.origin+item.url);notify("资源地址已复制")}} title="复制地址"><Clipboard size={15}/></button><button hidden={!allowed("media.delete")} className="danger" onClick={()=>removeMedia(item)} title="删除"><Trash2 size={15}/></button></div></div></article>)}</div>}</section>}
  {tab==="content"&&site&&<section className="admin-view content-admin-view"><HomeContentEditor site={site} products={products} posts={posts} media={media} onUpload={uploadMedia} onSave={async payload=>{setSite({...site,...await request<SiteContent>("/admin/api/website/content",token,{method:"PUT",body:JSON.stringify(payload)})});notify("首页内容已更新")}}/></section>}
  {tab==="leads"&&<section className="admin-view"><div className="lead-grid">{leads.map(lead=><div className="admin-card lead-item" key={lead.id}><span className={`admin-status ${lead.status==="NEW"?"is-live":""}`}>{lead.status}</span><h3>{lead.name} · {lead.subject||"官网咨询"}</h3><p>{lead.message}</p><a href={`mailto:${lead.contact}`}>{lead.contact}</a><div><button hidden={!allowed("leads.update")} onClick={async()=>{await request(`/admin/api/website/leads/${lead.id}/status`,token,{method:"PATCH",body:JSON.stringify({status:"PROCESSING"})});load()}}>开始跟进</button><button hidden={!allowed("leads.update")} onClick={async()=>{await request(`/admin/api/website/leads/${lead.id}/status`,token,{method:"PATCH",body:JSON.stringify({status:"CLOSED"})});load()}}>关闭</button></div></div>)}</div></section>}
  {tab==="settings"&&site&&<section className="admin-view"><WebsiteSettings site={site} media={media} onUpload={uploadMedia} onSave={async payload=>{const saved=await request<SiteContent>("/admin/api/website/site",token,{method:"PUT",body:JSON.stringify(payload)});setSite(saved);document.documentElement.dataset.markdownTheme=saved.markdownTheme||"classic";notify("站点设置已保存")}}/></section>}
  {tab==="redirects"&&<WebsiteRedirects allowed={allowed} token={token} request={request} notify={notify}/>}
  {tab==="automation"&&<WebsiteAutomationKeys allowed={allowed} token={token} notify={notify}/>}
  </main>{editing!==undefined&&<ProductEditor item={editing} media={media} downloadExtensions={formats.downloadExtensions} onUploadMedia={uploadMedia} onClose={()=>setEditing(undefined)} onSave={saveProduct}/>} {editingPost!==undefined&&<ArticleEditor item={editingPost} media={media} onUploadMedia={uploadMedia} onClose={()=>setEditingPost(undefined)} onSave={savePost}/>} {editingPage!==undefined&&<PageEditor item={editingPage} media={media} onUploadMedia={uploadMedia} onClose={()=>setEditingPage(undefined)} onSave={savePage}/>} {editingMedia&&<MediaEditor item={editingMedia} onClose={()=>setEditingMedia(undefined)} onSave={saveMedia}/>} {toast&&<div className={`admin-toast ${toastTone==="error"?"is-error":""}`} role={toastTone==="error"?"alert":"status"}>{toastTone==="error"?<X size={15}/>:<Check size={15}/>}{toast}</div>}</div>;
}

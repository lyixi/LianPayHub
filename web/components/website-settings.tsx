"use client";

import { AdminSaveActions } from "./admin-save-actions";
import { AdminHint } from "./admin-hint";
import { useState } from "react";
import { ChevronDown, ChevronUp, Plus, Trash2, Upload } from "lucide-react";
import { hasText, parseSiteLinks, safeProductActionUrl, type SiteContent, type SiteLink } from "@/lib/site-api";

type ImageAsset = { id: number; url: string; title?: string; fileName: string; contentType: string };
type Props = { site: SiteContent; media: ImageAsset[]; onUpload: (file: File) => Promise<ImageAsset | undefined>; onSave: (site: SiteContent) => Promise<void> };

function LinkSettings({ name, title, value }: { name: string; title: string; value?: string }) {
  const [links,setLinks] = useState<SiteLink[]>(() => parseSiteLinks(value));
  const move = (index: number, direction: number) => setLinks(items => { const next = [...items]; [next[index],next[index+direction]] = [next[index+direction],next[index]]; return next; });
  return <section className="site-setting-group"><header><h3>{title}</h3><button type="button" className="admin-secondary" disabled={links.length >= 20} onClick={() => setLinks(items => [...items,{label:"",url:""}])}><Plus size={15}/>添加链接</button></header>
    <input type="hidden" name={name} value={JSON.stringify(links)}/>
    {links.length ? <div className="site-link-list">{links.map((link,index) => <div className="site-link-row" key={index}>
      <label>标题<input aria-label={`${title}第${index+1}项标题`} required maxLength={80} value={link.label} onChange={event => setLinks(items => items.map((item,i) => i===index ? {...item,label:event.target.value} : item))}/></label>
      <label>链接<input aria-label={`${title}第${index+1}项链接`} required maxLength={2048} placeholder="/about 或 https://…" value={link.url} onChange={event => {event.target.setCustomValidity("");setLinks(items => items.map((item,i) => i===index ? {...item,url:event.target.value} : item))}} onBlur={event => event.target.setCustomValidity(safeProductActionUrl(event.target.value) ? "" : "请输入站内路径或 HTTP(S) 地址")}/></label>
      <div className="site-link-tools"><button type="button" aria-label={`上移${title}第${index+1}项`} disabled={index===0} onClick={() => move(index,-1)}><ChevronUp size={16}/></button><button type="button" aria-label={`下移${title}第${index+1}项`} disabled={index===links.length-1} onClick={() => move(index,1)}><ChevronDown size={16}/></button><button type="button" aria-label={`删除${title}第${index+1}项`} onClick={() => setLinks(items => items.filter((_,i) => i!==index))}><Trash2 size={16}/></button></div>
    </div>)}</div> : <p className="site-links-empty">暂无链接</p>}
  </section>;
}

function ImageSetting({ name, title, value, media, onUpload }: { name: string; title: string; value?: string; media: ImageAsset[]; onUpload: Props["onUpload"] }) {
  const [url,setUrl] = useState(value || "");
  const [busy,setBusy] = useState(false);
  const [error,setError] = useState("");
  return <div className="site-image-setting"><label htmlFor={`site-${name}`}>{title}</label><div className="site-image-input"><input id={`site-${name}`} name={name} value={url} maxLength={512} placeholder="留空不显示" onChange={event => setUrl(event.target.value)} list="site-image-library"/><label className="admin-secondary site-upload-button"><Upload size={15}/>{busy?"上传中…":"上传"}<input type="file" aria-label={`上传${title}`} accept="image/*" disabled={busy} onChange={async event => {const file=event.target.files?.[0];event.target.value="";if(!file)return;setBusy(true);setError("");try{const asset=await onUpload(file);if(asset)setUrl(asset.url);else setError("上传失败，请重试。")}catch{setError("上传失败，请重试。")}finally{setBusy(false)}}}/></label></div>
    <select aria-label={`从媒体库选择${title}`} value="" onChange={event => setUrl(event.target.value)}><option value="">从媒体库选择</option>{media.filter(asset => asset.contentType?.startsWith("image/")).map(asset => <option key={asset.id} value={asset.url}>{asset.title || asset.fileName}</option>)}</select>
    {hasText(url) && safeProductActionUrl(url) && <div className="site-image-preview"><img src={url} alt={`${title}预览`}/><button type="button" onClick={() => setUrl("")}>移除</button></div>}{error && <p role="alert">{error}</p>}
  </div>;
}

export function WebsiteSettings({ site, media, onUpload, onSave }: Props) {
  const [saving,setSaving]=useState(false);
  const [error,setError]=useState("");
  const field = (name: string, title: string, maxLength = 200, multiline = false, required = false) => <label key={name}>{title}{required && <span aria-hidden="true"> *</span>}{multiline ? <textarea name={name} defaultValue={site[name] || ""} maxLength={maxLength} placeholder="留空不显示"/> : <input name={name} defaultValue={site[name] || ""} required={required} maxLength={maxLength} placeholder={required?undefined:"留空不显示"}/>}</label>;
  return <form id="site-settings-form" className="settings-form admin-card site-settings-form" onSubmit={async event => {
    event.preventDefault();if(saving)return;const values=Object.fromEntries(new FormData(event.currentTarget));
    for(const name of ["navigationJson","footerLinksJson"])if(JSON.parse(String(values[name])).some((link:SiteLink) => !hasText(link.label) || !safeProductActionUrl(link.url))){setError("请填写完整的链接标题和有效地址，或删除多余的行。");return;}
    setSaving(true);setError("");try{await onSave({...site,...values} as SiteContent)}catch(error){setError((error as Error).message || "保存失败，请重试。")}finally{setSaving(false)}
  }}>
    <section className="site-setting-group"><header><div><h3><AdminHint text="顶部导航显示公司全称，首页与页脚使用品牌简称；说明、按钮文案和图片均可清空后隐藏。">品牌信息</AdminHint></h3></div></header><div className="site-setting-grid">{field("name","公司全称",80,false,true)}{field("brandName","品牌简称",80)}{[ ["logoUrl","品牌标识"],["faviconUrl","浏览器图标"] ].map(([name,title]) => <ImageSetting key={name} name={name} title={title} value={site[name]} media={media} onUpload={onUpload}/>)}</div></section>
    <section className="site-setting-group"><header><h3>显示样式</h3></header><div className="site-setting-grid"><label>网站主题<select name="themeKey" defaultValue={site.themeKey || "graphite"}><option value="graphite">石墨朱红</option><option value="forest">森林绿</option></select></label><label>Markdown 正文样式<select name="markdownTheme" defaultValue={site.markdownTheme || "classic"}><option value="classic">经典阅读</option><option value="compact">紧凑文档</option><option value="editorial">编辑排版</option></select></label></div></section>
    <LinkSettings name="navigationJson" title="顶部导航" value={site.navigationJson}/>
    <section className="site-setting-group"><header><h3>页脚与联系</h3></header><div className="site-setting-grid">{field("contactHeading","联系标题")}{field("contactDescription","联系说明",600,true)}{field("email","联系邮箱",160)}{field("contactActionLabel","联系按钮文字",80)}{field("footerCopyright","版权信息",160)}{field("footerSignature","页脚署名",160)}{field("icpNumber","备案号",80)}{field("footerProductsHeading","产品列标题",80)}{field("footerLinksHeading","链接列标题",80)}{field("footerContactHeading","联系列标题",80)}{field("footerAllProductsLabel","全部产品按钮文字",80)}</div></section>
    <LinkSettings name="footerLinksJson" title="页脚链接" value={site.footerLinksJson}/>
    <section className="site-setting-group"><header><h3>动态列表页</h3></header><div className="site-setting-grid">{field("newsHeading","列表页标题")}{field("newsIntro","列表页说明",600,true)}</div></section>
    <details className="site-setting-group"><summary>按钮与空列表文案</summary><div className="site-setting-grid">{field("heroActionLabel","首页轮播按钮",80)}{field("productActionLabel","产品卡片按钮",80)}{field("companyActionLabel","公司介绍按钮",80)}{field("journalActionLabel","全部文章按钮",80)}{field("productsEmptyTitle","暂无产品说明")}{field("journalEmptyTitle","暂无文章标题")}{field("journalEmptyDescription","暂无文章说明",600,true)}</div></details>
    <section className="site-setting-group"><header><div><h3><AdminHint text="首页标题留空时使用公司名称；文章与独立页面保留各自的 SEO 设置。">搜索与分享</AdminHint></h3></div></header><div className="site-setting-grid">{field("seoTitle","首页搜索标题")}{field("seoDescription","首页搜索说明",600,true)}{field("seoKeywords","搜索关键词",600)}<ImageSetting name="socialImageUrl" title="默认分享图片" value={site.socialImageUrl} media={media} onUpload={onUpload}/></div></section>
    <datalist id="site-image-library">{media.filter(asset => asset.contentType?.startsWith("image/")).map(asset => <option key={asset.id} value={asset.url}>{asset.title || asset.fileName}</option>)}</datalist>
    <AdminSaveActions form="site-settings-form" className="site-settings-save" saving={saving} error={error}/>
  </form>;
}

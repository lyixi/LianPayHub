"use client";

import { useEffect, useState } from "react";
import { RefreshCw } from "lucide-react";
import { CartesianGrid, Line, LineChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import type { Article, ContentPage, Product } from "@/lib/site-api";

const periods = { TODAY: "今天", YESTERDAY: "昨天", WEEK: "最近7天", MONTH: "最近30天" };
const categories = { PRODUCT: "产品", ACTION: "按钮", ARTICLE: "新闻", PAGE: "页面" };
type Period = keyof typeof periods;
type Category = keyof typeof categories;
type Report = {
  points: { label: string; views: number; clicks: number }[];
  rankings: Partial<Record<Category, {target: string; hits: number}[]>>;
  started: string; updated: string;
};
type Props = {
  products: Product[]; posts: Article[]; pages: ContentPage[]; token: string;
  request: <T>(path: string, token: string, options?: RequestInit) => Promise<T>;
};

function Trend({ points }: Pick<Report, "points">) {
  const views = points.reduce((total,p) => total+p.views,0);
  const clicks = points.reduce((total,p) => total+p.clicks,0);
  const dot = points.length <= 7 ? { r: 3, strokeWidth: 1.5 } : false;
  return <div className="traffic-trend">
    <div className="traffic-values">
      <div><span>详情访问</span><strong>{views.toLocaleString()}</strong></div>
      <div><span>按钮点击</span><strong>{clicks.toLocaleString()}</strong></div>
    </div>
    <div className="traffic-chart">
      <ResponsiveContainer width="100%" height="100%" minWidth={0}>
        <LineChart data={points} margin={{top:10,right:20,left:0,bottom:0}}>
          <CartesianGrid vertical={false} stroke="#d4ddd7" strokeDasharray="3 4"/>
          <XAxis dataKey="label" minTickGap={16} interval="preserveStartEnd" tickMargin={9} tickLine={false} axisLine={false}/>
          <YAxis allowDecimals={false} width="auto" tickMargin={8} tickLine={false} axisLine={false} domain={[0, (max:number) => Math.max(4,max)]}/>
          <Tooltip cursor={{stroke:"#9bafa4"}} contentStyle={{borderColor:"#d4ddd7",borderRadius:6}}/>
          <Line dataKey="views" name="详情访问" stroke="#24684f" strokeWidth={2.5} dot={dot} isAnimationActive={false}/>
          <Line dataKey="clicks" name="按钮点击" stroke="#a64034" strokeWidth={2.5} strokeDasharray="6 3" dot={dot} isAnimationActive={false}/>
        </LineChart>
      </ResponsiveContainer>
      {!views && !clicks && <span className="traffic-zero">这段时间暂无访问或点击</span>}
    </div>
  </div>;
}

export function WebsiteTraffic({ products, posts, pages, token, request }: Props) {
  const [period,setPeriod] = useState<Period>("WEEK");
  const [category,setCategory] = useState<Category>("PRODUCT");
  const [refresh,setRefresh] = useState(0);
  const [data,setData] = useState<Report>();
  const [error,setError] = useState(false);
  useEffect(() => {
    const controller = new AbortController();
    setError(false);
    setData(undefined);
    request<Report>("/admin/api/website/traffic?period="+period,token,{signal:controller.signal})
      .then(result => {
        if (controller.signal.aborted) return;
        if (!Array.isArray(result?.points) || !result.rankings) throw new Error();
        setData(result);
      }).catch(() => { if (!controller.signal.aborted) setError(true); });
    return () => controller.abort();
  }, [period,refresh,token,request]);

  const rows = data?.rankings[category] || [];
  function title(target: string) {
    const [kind,id,actionId] = target.split(":");
    if (kind === "PAGE") return pages.find(item => item.id === Number(id))?.title || "已删除页面 #"+id;
    if (kind === "ARTICLE") return posts.find(item => item.id === Number(id))?.title || "已删除新闻 #"+id;
    const product = products.find(item => item.id === Number(id));
    const name = product?.name || "已删除产品 #"+id;
    if (kind !== "ACTION") return name;
    const actions = product?.actions || [];
    const action = actions.find(item => item.actionId === actionId);
    const label = action?.label || "已删除按钮 "+actionId.slice(0,6);
    const duplicate = action && actions.some(item => item !== action && item.label === label);
    return name+" · "+label+(duplicate ? " #"+(actions.indexOf(action)+1) : "");
  }
  const retry = () => setRefresh(value => value+1);
  return <section className="traffic" aria-label="访问与点击统计">
    <header>
      <h3>访问与点击</h3>
      <div className="traffic-period" role="group" aria-label="统计时间">
        {(Object.keys(periods) as Period[]).map(key =>
          <button key={key} aria-pressed={period===key} onClick={() => setPeriod(key)}>{periods[key]}</button>)}
      </div>
      <button className="traffic-refresh" onClick={retry} aria-label="刷新统计" title="刷新统计"><RefreshCw size={15}/></button>
    </header>
    {data ? <>
      <div className="traffic-grid">
        <Trend points={data.points}/>
        <div className="traffic-ranks">
          <div className="traffic-tabs" role="group" aria-label="排行榜分类">
            <b>排行榜</b>
            {(Object.keys(categories) as Category[]).map(key =>
              <button key={key} aria-pressed={category===key} onClick={() => setCategory(key)}>{categories[key]}</button>)}
          </div>
          {rows.length ? <ol aria-label={categories[category]+"排行榜"}>{rows.map(({target,hits},index) => {
            const name=title(target);
            return <li key={target}>
              <span>{String(index+1).padStart(2,"0")}</span>
              <div><div title={name}>{name}</div>
                <i style={{width:100*hits/rows[0].hits+"%",background:category==="ACTION"?"var(--accent)":"var(--accent-secondary)"}}/>
              </div>
              <strong>{hits.toLocaleString()}</strong>
            </li>;
          })}</ol> : <p>暂无{categories[category]}{category==="ACTION"?"点击":"访问"}记录</p>}
        </div>
      </div>
      <footer>北京时间 · {data.updated} 更新<span>自 {data.started} 起统计 · 已去重</span></footer>
    </> : <div className="traffic-message" role="status">{error ? <>统计加载失败<button onClick={retry}>重试</button></> : "正在加载统计…"}</div>}
  </section>;
}

import assert from "node:assert/strict";
import { chromium } from "playwright";
import { resolve } from "node:path";

const root = resolve(import.meta.dirname, "../../src/main/resources/static");
const browser = await chromium.launch({executablePath:process.env.CHROME_BIN});
try {
  const page = await browser.newPage({viewport:{width:1360,height:920}});
  const errors = [];
  page.on("pageerror",error=>errors.push(error.message));
  page.setDefaultTimeout(15000);
  await page.addInitScript(()=>localStorage.setItem("websiteAdminToken","mock"));
  let fail = false;
  await page.route("**/*",async route=>{
    const url = new URL(route.request().url());
    const path = url.pathname;
    if (path === "/admin/dashboard") return route.fulfill({path:root+"/website-admin/index.html"});
    if (!path.startsWith("/admin/api/")) return route.fulfill({path:root+path});
    let data=[];
    if (path.endsWith("/me")) data={role:"WEBSITE_ADMIN",permissions:["products","articles","pages","media","content","leads"].map(x=>x+".read")};
    if (path.endsWith("/products")) data=[{id:1,name:"写作助手",slug:"write",status:"PUBLISHED",actions:[{actionId:"abc",label:"下载 Windows 版"}]}];
    if (path.endsWith("/articles")) data=[{id:1,title:"新版本发布",status:"PUBLISHED"}];
    if (path.endsWith("/pages")) data=[{id:1,title:"关于我们",status:"PUBLISHED"}];
    if (path.endsWith("/traffic")) {
      if (fail) return route.fulfill({status:503,json:{code:503}});
      const period = url.searchParams.get("period");
      const length={TODAY:14,YESTERDAY:24,WEEK:7,MONTH:30}[period];
      data={updated:"2026-12-29 13:45",started:"2026-12-01 08:00",
        points:Array.from({length},(_,i)=>({label:length===7||length===30?"12/"+(i+1):i+":00",
          views:15+((i*41)%27),clicks:4+((i*11)%15)})),
        rankings:{PRODUCT:[{target:"PRODUCT:1",hits:length}],ACTION:[{target:"ACTION:1:abc",hits:7}],
          ARTICLE:[{target:"ARTICLE:1",hits:6}],PAGE:[{target:"PAGE:1",hits:3}]}};
    }
    return route.fulfill({json:{code:0,data}});
  });
  await page.goto("http://localhost/admin/dashboard");
  const panel=page.locator(".traffic");
  await panel.locator(".recharts-line-curve").first().waitFor();
  for (const [label,count] of [["今天",14],["昨天",24],["最近30天",30],["最近7天",7]]) {
    await panel.getByRole("button",{name:label,exact:true}).click();
    await panel.locator("li strong").filter({hasText:new RegExp("^"+count+"$")}).waitFor();
  }
  for (const [label,name] of [["新闻","新版本发布"],["页面","关于我们"],["按钮","写作助手 · 下载 Windows 版"]]) {
    await panel.getByRole("button",{name:label,exact:true}).click();
    await panel.getByText(name,{exact:true}).waitFor();
  }
  for (const width of [1360,1024,390,320]) {
    await page.setViewportSize({width,height:920});
    await page.waitForTimeout(300);
    assert.ok(await panel.evaluate(el=>el.scrollWidth<=el.clientWidth+1), "overflow "+width);
    if(process.env.TRAFFIC_SCREENSHOTS) await panel.screenshot({path:resolve(process.env.TRAFFIC_SCREENSHOTS,width+".png")});
  }
  fail=true;
  await panel.getByRole("button",{name:"刷新统计"}).click();
  await panel.getByText("重试").waitFor();
  fail=false;
  await panel.getByText("重试").click();
  await panel.locator("ol").waitFor();
  assert.deepEqual(errors,[]);
  console.log("Traffic ranges, rankings, responsive layouts and retry passed");
} finally { await browser.close(); }

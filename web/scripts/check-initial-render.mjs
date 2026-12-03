import assert from "node:assert/strict";
import { chromium } from "playwright";

const base=process.env.CHECK_BASE_URL || "http://127.0.0.1:8888";
const browser=await chromium.launch({headless:true});
const results=[];
async function instrument(page){
  await page.addInitScript(() => {
    window.initialRender={frames:[],shifts:[],names:[]};
    const collect=()=>{
      const hero=document.querySelector(".showcase-intro h1");
      const name=hero?.textContent;
      if(name && window.initialRender.names.at(-1)!==name)window.initialRender.names.push(name);
      if(hero && window.initialRender.frames.length<180){
        const rect=selector=>{const element=document.querySelector(selector);if(!element)return null;const box=element.getBoundingClientRect();return {top:box.top+scrollY,height:box.height}};
        window.initialRender.frames.push({hero:name,header:document.querySelector(".brand>span:last-child")?.textContent,products:document.querySelectorAll(".product-catalog>a").length,articles:document.querySelectorAll(".journal-card").length,feature:rect(".showcase-feature"),catalog:rect(".products-section"),journal:rect(".journal")});
      }
      requestAnimationFrame(collect);
    };
    requestAnimationFrame(collect);
    new PerformanceObserver(list=>{for(const entry of list.getEntries())if(!entry.hadRecentInput)window.initialRender.shifts.push(entry.value)}).observe({type:"layout-shift",buffered:true});
  });
}
try {
  for(const width of [1440,390]){
    const context=await browser.newContext({viewport:{width,height:950},reducedMotion:"reduce",colorScheme:"light"});
    const page=await context.newPage();const errors=[];const apiRequests=[];
    page.on("pageerror",error=>errors.push(error.message));page.on("console",message=>{if(message.type()==="error")errors.push(message.text())});
    await instrument(page);
    await page.route("**/api/site/v1/**",route=>{apiRequests.push(route.request().url());return route.abort()});
    await page.route("**/*",async route=>{
      const type=route.request().resourceType();if(["script","image","font"].includes(type))await new Promise(resolve=>setTimeout(resolve,type==="script"?350:1000));
      await route.fallback();
    });
    for(const attempt of ["load","refresh"]){
      if(attempt==="load")await page.goto(base+"/",{waitUntil:"networkidle"});else await page.reload({waitUntil:"networkidle"});
      await page.waitForFunction(()=>document.documentElement.dataset.siteReady==="true");
      await page.waitForFunction(()=>window.initialRender.frames.length>=90);
      const data=await page.evaluate(()=>({initial:JSON.parse(document.getElementById("site-bootstrap").textContent),...window.initialRender,overflow:document.documentElement.scrollWidth>innerWidth}));
      await import("node:fs/promises").then(fs=>fs.writeFile(`/tmp/initial-render-debug-${width}.json`,JSON.stringify(data)));
      const expected=data.initial.site.brandName || data.initial.site.name;
      assert.deepEqual(data.names,[expected+"。"],"the hero must never show the full-name/default intermediate state");
      assert.ok(data.frames.length);for(const frame of data.frames){assert.equal(frame.header,data.initial.site.name);assert.equal(frame.products,data.initial.products.length);assert.equal(frame.articles,Math.min(3,data.initial.articles.length));}
      for(const field of ["feature","catalog","journal"])for(const dimension of ["top","height"]){const values=data.frames.map(frame=>frame[field]?.[dimension]).filter(value=>value!==undefined);if(values.length)assert.ok(Math.max(...values)-Math.min(...values)<=1,`${field}.${dimension} changed after first display: ${Math.min(...values)}..${Math.max(...values)}`);}
      const cls=data.shifts.reduce((sum,value)=>sum+value,0);assert.ok(cls<.02,`CLS ${cls}`);assert.equal(data.overflow,false);assert.deepEqual(apiRequests,[]);assert.deepEqual(errors,[]);
      await page.screenshot({path:`/tmp/initial-render-${width}-${attempt}.png`});
      results.push({width,attempt,cls,firstFrameUsesCompleteData:true,apiRequests:apiRequests.length});
    }
    await context.close();
  }
  // An older/static shell still waits for every first-view response, even when responses arrive out of order.
  const page=await browser.newPage({viewport:{width:1440,height:950},reducedMotion:"reduce"});await instrument(page);
  await page.route(base+"/",async route=>{const response=await route.fetch();const body=(await response.text()).replace(/<script id="site-bootstrap" type="application\/json">[\s\S]*?<\/script>/,"");await route.fulfill({response,body})});
  let releaseSite;const siteGate=new Promise(resolve=>releaseSite=resolve);
  await page.route("**/api/site/v1/site",async route=>{await siteGate;await route.continue()});
  const productsResponse=page.waitForResponse(response=>response.url().endsWith("/api/site/v1/products"));
  await page.goto(base+"/",{waitUntil:"domcontentloaded"});await productsResponse;
  assert.equal(await page.locator(".showcase-intro,.site-header").count(),0);assert.equal(await page.locator(".route-loading").count(),1);
  releaseSite();await page.waitForFunction(()=>document.documentElement.dataset.siteReady==="true");
  const names=await page.evaluate(()=>window.initialRender.names);assert.equal(names.length,1);
  results.push({staticShellWaitsForSiteSettings:true});await page.close();
  console.log(JSON.stringify(results));
}finally{await browser.close();}

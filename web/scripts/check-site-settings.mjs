import { chromium } from "playwright";
import assert from "node:assert/strict";

const base=process.env.CHECK_BASE_URL || "http://127.0.0.1:8888";
const browser=await chromium.launch({headless:true});
const page=await browser.newPage({viewport:{width:1440,height:1000}});
const errors=[];page.on("pageerror",error=>errors.push(error.message));
let token,originalSite,uploaded;
async function raw(path,method="GET",data){const response=await page.request.fetch(base+path,{method,headers:{Authorization:`Bearer ${token}`},data});return response.json();}
async function admin(path,method="GET",data){const body=await raw(path,method,data);assert.equal(body.code,0,`${path}: ${body.message}`);return body.data;}
async function settings(){await page.goto(base+"/admin/",{waitUntil:"networkidle"});if(page.viewportSize().width<980)await page.locator(".mobile-menu").click();await page.getByRole("button",{name:"站点设置",exact:true}).click();await page.locator(".site-settings-form").waitFor();await page.locator(".site-settings-form details summary").click();}
async function save(){const response=page.waitForResponse(response=>response.url().endsWith("/admin/api/website/site")&&response.request().method()==="PUT");await page.locator("#admin-page-actions").getByRole("button",{name:"保存",exact:true}).click();const body=await(await response).json();assert.equal(body.code,0,body.message);return body.data;}
try{
  await page.goto(base+"/admin/",{waitUntil:"networkidle"});await page.getByRole("button",{name:"验证并进入"}).click();await page.locator(".admin-shell").waitFor();token=await page.evaluate(()=>localStorage.getItem("websiteAdminToken"));originalSite=await admin("/admin/api/website/site");
  await settings();
  for(const [name,value] of Object.entries({brandName:"设置验收品牌",seoTitle:"后台管理的搜索标题",seoDescription:"后台管理的搜索说明",seoKeywords:"可编辑,关键词",footerSignature:"可编辑的页脚署名",newsHeading:"可编辑的动态标题",newsIntro:"可编辑的动态说明",heroActionLabel:"查看详情",productActionLabel:"了解此产品"}))await page.locator(`[name=${name}]`).fill(value);
  const uploadResponse=page.waitForResponse(response=>response.url().endsWith("/admin/api/website/media")&&response.request().method()==="POST");
  await page.getByLabel("上传品牌标识",{exact:true}).setInputFiles({name:"site-settings-check.png",mimeType:"image/png",buffer:Buffer.from("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=","base64")});
  const uploadBody=await(await uploadResponse).json();assert.equal(uploadBody.code,0);uploaded=uploadBody.data;
  await page.waitForFunction(url=>document.querySelector("[name=logoUrl]")?.value===url,uploaded.url);
  await page.locator("[name=faviconUrl]").fill(uploaded.url);await page.locator("[name=socialImageUrl]").fill(uploaded.url);
  await page.locator(".site-setting-group").filter({has:page.getByRole("heading",{name:"顶部导航",exact:true})}).getByRole("button",{name:"添加链接"}).click();
  const navItems=await page.locator('[name=navigationJson]').inputValue();const nav=JSON.parse(navItems);
  await page.getByLabel(`顶部导航第${nav.length}项标题`,{exact:true}).fill("支持中心");await page.getByLabel(`顶部导航第${nav.length}项链接`,{exact:true}).fill("/about");
  const saved=await save();assert.equal(saved.brandName,"设置验收品牌");assert.equal(saved.logoUrl,uploaded.url);assert.equal(saved.footerSignature,"可编辑的页脚署名");
  assert.equal((await raw("/admin/api/website/media/"+uploaded.id,"DELETE")).code,409,"site images must be protected from deletion");
  for(const width of [1440,768,390]){
    await page.setViewportSize({width,height:1000});await settings();assert.equal(await page.locator('[name=brandName]').inputValue(),"设置验收品牌");assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false,`admin overflow at ${width}`);await page.screenshot({path:`/tmp/site-settings-admin-${width}.png`,fullPage:true});
    await page.goto(base+"/",{waitUntil:"networkidle"});assert.equal(await page.locator(".showcase-intro h1").textContent(),"设置验收品牌。");assert.equal(await page.locator(".brand-mark img").getAttribute("src"),uploaded.url);assert.equal(await page.locator(".footer-bottom>span").textContent(),"可编辑的页脚署名");assert.equal(await page.title(),"后台管理的搜索标题");assert.equal(await page.locator('link[rel=icon]').getAttribute("href"),uploaded.url);assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false,`home overflow at ${width}`);await page.screenshot({path:`/tmp/site-settings-home-${width}.png`,fullPage:true});
    const toggle=page.getByRole("button",{name:"打开导航菜单"});
    if(await toggle.isVisible()){await toggle.click();await page.locator("#mobile-site-nav").getByRole("link",{name:"支持中心"}).waitFor({state:"visible"});}
    else assert.equal(await page.locator('.nav-glass nav').getByRole("link",{name:"支持中心"}).count(),1);
  }
  await page.goto(base+"/news",{waitUntil:"networkidle"});assert.equal(await page.locator(".news-page h1").textContent(),"可编辑的动态标题");assert.equal(await page.locator(".news-page header p").textContent(),"可编辑的动态说明");
  await page.setViewportSize({width:1440,height:1000});await settings();
  for(const name of ["logoUrl","faviconUrl","socialImageUrl","footerSignature","newsHeading","newsIntro","heroActionLabel","productActionLabel","companyActionLabel","journalActionLabel","contactActionLabel","productsEmptyTitle","journalEmptyTitle","journalEmptyDescription"])await page.locator(`[name=${name}]`).fill("");
  for(const title of ["顶部导航","页脚链接"]){let remove=page.getByRole("button",{name:new RegExp(`删除${title}第`)});while(await remove.count())await remove.first().click();}
  const cleared=await save();assert.equal(cleared.navigationJson,"[]");assert.equal(cleared.footerLinksJson,"[]");
  await page.goto(base+"/",{waitUntil:"networkidle"});for(const selector of [".brand-mark",".footer-brand img",".footer-bottom>span",".showcase-feature-copy>a",".product-copy b",".product-item-copy b",".company-links",".journal>header>a",".footer-mail",".footer-nav a[href='/about']"]){assert.equal(await page.locator(selector).count(),0,selector);}
  assert.equal(await page.locator('.nav-glass nav a').count(),0);assert.equal(await page.locator('link[rel=icon]').count(),0);
  await page.goto(base+"/news",{waitUntil:"networkidle"});assert.equal(await page.locator('.news-page>header').count(),0);
  assert.deepEqual(errors,[]);
  console.log(JSON.stringify({settingsSaveAndReload:true,imageUpload:true,mediaDeletionProtected:true,navigationAndMobileMenu:true,seoAndFavicon:true,clearHidesContent:true,responsive:[1440,768,390]}));
}finally{
  try{if(originalSite)await admin("/admin/api/website/site","PUT",originalSite);if(uploaded)await admin("/admin/api/website/media/"+uploaded.id,"DELETE");}finally{await browser.close();}
}

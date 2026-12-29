import {chromium} from "playwright";
import assert from "node:assert/strict";

const base=process.env.CHECK_BASE_URL||"http://127.0.0.1:8888";
const browser=await chromium.launch({headless:true});
const page=await browser.newPage({viewport:{width:1440,height:1000}});
const slug=`optional-copy-${Date.now()}`;
let token,originalSite,product;
const changedFields=["heroTitle","heroDescription","productsHeading","productsIntro","companyHeading","companyDescription","companyPrinciplesJson","journalHeading","contactHeading","contactDescription","email","footerCopyright","heroCarouselJson"];
async function admin(path,method="GET",data){const response=await page.request.fetch(base+path,{method,headers:{Authorization:`Bearer ${token}`},data});const body=await response.json();assert.equal(body.code,0,`${path}: ${body.message}`);return body.data;}
async function contentEditor(){await page.goto(base+"/admin/",{waitUntil:"networkidle"});await page.getByRole("button",{name:"首页内容",exact:true}).click();await page.locator("input[name=heroTitle]").waitFor();}
async function saveHome(){const response=page.waitForResponse(response=>response.url().endsWith("/admin/api/website/site")&&response.request().method()==="PUT");await page.locator(".content-savebar").getByRole("button",{name:"保存",exact:true}).click();assert.equal((await(await response).json()).code,0);}
try{
  await page.goto(base+"/admin/",{waitUntil:"networkidle"});await page.getByRole("button",{name:"验证并进入"}).click();await page.locator(".admin-shell").waitFor();token=await page.evaluate(()=>localStorage.getItem("websiteAdminToken"));
  originalSite=await admin("/admin/api/website/site");
  await contentEditor();await page.locator("input[name=heroTitle]").fill("可编辑的首屏主张");await page.locator("textarea[name=heroDescription]").fill("可编辑的首屏说明");await saveHome();
  await page.goto(base+"/",{waitUntil:"networkidle"});assert.equal(await page.locator(".showcase-intro-bottom strong").textContent(),"可编辑的首屏主张");assert.equal(await page.locator(".showcase-intro-bottom p span").textContent(),"可编辑的首屏说明");
  await contentEditor();for(const field of ["heroTitle","heroDescription","productsHeading","productsIntro","companyHeading","companyDescription","journalHeading"])await page.locator(`[name=${field}]`).fill("");await saveHome();
  const blank=await admin("/admin/api/website/site");for(const field of ["heroTitle","heroDescription","productsIntro","companyDescription"])assert.equal(blank[field],"");
  await contentEditor();assert.equal(await page.locator("input[name=heroTitle]").inputValue(),"");
  await admin("/admin/api/website/site","PUT",{...blank,companyPrinciplesJson:"[]",contactHeading:"",contactDescription:"",email:"",footerCopyright:"",heroCarouselJson:JSON.stringify([{type:"custom",title:"轮播标题保留",description:"",href:"https://example.com"}])});
  for(const width of [1440,390]){
    await page.setViewportSize({width,height:width===390?844:1000});await page.goto(base+"/",{waitUntil:"networkidle"});
    for(const selector of [".showcase-intro-bottom p",".showcase-feature-copy>p",".products-section>header",".company-story",".journal>header h2",".footer-lead",".footer-bottom small"])assert.equal(await page.locator(selector).count(),0,selector);
    assert.equal(await page.locator(".showcase-feature-copy h2").textContent(),"轮播标题保留");
    assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);
    await page.screenshot({path:`/tmp/optional-copy-${width}.png`,fullPage:true});
  }
  await page.setViewportSize({width:1440,height:1000});await contentEditor();await page.getByRole("button",{name:"产品管理",exact:true}).click();await page.getByRole("button",{name:"新建产品",exact:true}).click();
  await page.locator("#product-editor-form [name=slug]").fill(slug);await page.locator("#product-editor-form [name=name]").fill("无说明产品");
  assert.equal(await page.locator("[name=tagline]").getAttribute("required"),null);
  const createResponse=page.waitForResponse(response=>response.url().endsWith("/admin/api/website/products")&&response.request().method()==="POST");
  await page.locator(".product-editor-header").getByRole("button",{name:"发布",exact:true}).click();const created=await(await createResponse).json();assert.equal(created.code,0,created.message);product=created.data;
  assert.equal(product.tagline,"");
  await page.goto(base+"/product/"+slug,{waitUntil:"networkidle"});assert.equal(await page.locator(".product-hero>p").count(),0);assert.equal(await page.locator(".detail-app p,.detail-assist").count(),0);assert.equal(await page.locator(".product-story").count(),0);
  assert.equal(await page.title(),"无说明产品");
  console.log(JSON.stringify({adminEditAndClear:true,clearSurvivesReload:true,noFallbackDescriptions:true,productDescriptionOptional:true,seoTitleWithoutSeparator:true,responsive:[1440,390]}));
}finally{
  try{
    if(originalSite){const current=await admin("/admin/api/website/site");for(const field of changedFields)current[field]=originalSite[field]??null;await admin("/admin/api/website/site","PUT",current);}
    if(product)await admin("/admin/api/website/products/"+product.id,"DELETE");
  }finally{await browser.close();}
}

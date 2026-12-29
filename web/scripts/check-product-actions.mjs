import { chromium } from "playwright";
import { randomUUID } from "node:crypto";
import { execFileSync } from "node:child_process";
import assert from "node:assert/strict";

const base=process.env.CHECK_BASE_URL || "http://127.0.0.1:8888";
const browser=await chromium.launch({headless:true});
const page=await browser.newPage({viewport:{width:1440,height:1000}});
page.setDefaultTimeout(15000);
const slug=`buttons-check-${Date.now()}`;
let token,product,keyInfo,secret,uploaded;
async function admin(path,method="GET",data){
  const response=await page.request.fetch(`${base}${path}`,{method,headers:{Authorization:`Bearer ${token}`},data});
  const body=await response.json();assert.equal(body.code,0,`${path}: ${body.message}`);return body.data;
}
async function tool(name,args){
  const response=await page.request.post(`${base}/mcp/website`,{headers:{Authorization:`Bearer ${secret}`},data:{jsonrpc:"2.0",id:1,method:"tools/call",params:{name,arguments:name.endsWith("_update")?{...args,idempotencyKey:randomUUID()}:args}}});
  const body=await response.json();assert.ok(!body.error&&!body.result?.isError,`${name}: ${JSON.stringify(body)}`);return body.result.structuredContent.data;
}
async function openEditor(){
  await page.goto(`${base}/admin/`,{waitUntil:"networkidle"});
  await page.getByRole("button",{name:"产品管理",exact:true}).click();
  await page.locator(".product-admin-row").filter({hasText:slug}).getByRole("button",{name:"编辑",exact:true}).click();
  await page.locator(".product-actions-editor").waitFor();
}
async function save(){
  const pending=page.waitForResponse(response=>response.url().endsWith(`/admin/api/website/products/${product.id}`)&&response.request().method()==="PUT");
  await page.locator(".product-editor-header").getByRole("button",{name:"发布",exact:true}).click();
  const body=await(await pending).json();assert.equal(body.code,0,body.message);
  await page.locator(".product-editor-drawer").waitFor({state:"hidden"});return body.data;
}
try{
  await page.goto(`${base}/admin/`,{waitUntil:"networkidle"});
  await page.getByRole("button",{name:"验证并进入"}).click();
  await page.locator(".admin-shell").waitFor();
  token=await page.evaluate(()=>localStorage.getItem("websiteAdminToken"));
  product=await admin("/admin/api/website/products","POST",{slug,name:"产品按钮验收",tagline:"下载与网站入口独立",sortOrder:-999});
  await page.route("**/admin/api/website/media",async route => {
    if(route.request().method()!=="GET")return route.continue();
    const response=await route.fetch();const body=await response.json();body.data=body.data.filter(file=>file.contentType?.startsWith("image/")||file.contentType?.startsWith("video/"));
    await route.fulfill({response,json:body});
  });
  await openEditor();
  await page.getByRole("button",{name:"选择按钮 1 的文件",exact:true}).click();
  assert.equal(await page.getByLabel("已有文件",{exact:true}).isDisabled(),true);
  assert.equal(await page.getByLabel("已有文件",{exact:true}).locator("option").textContent(),"暂无可选文件");
  await page.getByText("媒体库尚无安装包或下载文件，请先上传。",{exact:true}).waitFor();
  await page.locator(".product-action-picker").screenshot({path:"/tmp/product-files-empty.png"});
  await page.setViewportSize({width:390,height:844});await page.locator(".product-action-picker").scrollIntoViewIfNeeded();
  assert.equal(await page.locator(".product-editor-drawer").evaluate(item=>item.scrollWidth>item.clientWidth),false);
  await page.locator(".product-action-picker").screenshot({path:"/tmp/product-files-empty-390.png"});
  await page.setViewportSize({width:1440,height:1000});
  await page.getByRole("button",{name:"收起文件选择",exact:true}).click();
  await page.unroute("**/admin/api/website/media");
  let rows=page.locator(".product-action-row");assert.equal(await rows.count(),2);
  assert.equal(await rows.nth(0).locator(".product-action-title").inputValue(),"下载安装包");
  assert.equal(await rows.nth(1).locator(".product-action-title").inputValue(),"前往官网");
  await rows.nth(0).locator(".product-action-title").fill("下载 Windows 版");
  await rows.nth(1).locator(".product-action-title").fill("访问产品官网");
  await rows.nth(1).locator(".product-action-link input").fill("https://example.com/official");
  const zip=execFileSync("python3",["-c","import io,zipfile,sys; b=io.BytesIO(); z=zipfile.ZipFile(b,'w'); z.writestr('readme.txt','Product action upload check'); z.close(); sys.stdout.buffer.write(b.getvalue())"]);
  let uploadRequests=0;
  page.on("request",request=>{if(request.url().endsWith("/admin/api/website/media")&&request.method()==="POST")uploadRequests++;});
  await rows.nth(0).getByRole("button",{name:"选择按钮 1 的文件",exact:true}).click();
  const picker=page.locator(".product-action-picker");
  const invalid=await page.evaluateHandle(()=>{const data=new DataTransfer();data.items.add(new File(["invalid"],"bad.txt",{type:"text/plain"}));return data;});
  await picker.dispatchEvent("drop",{dataTransfer:invalid});await picker.getByRole("alert").waitFor();
  assert.equal(uploadRequests,0);await invalid.dispose();
  const multiple=await page.evaluateHandle(()=>{const data=new DataTransfer();data.items.add(new File(["a"],"one.zip"));data.items.add(new File(["b"],"two.zip"));return data;});
  await picker.dispatchEvent("drop",{dataTransfer:multiple});await picker.getByText("一次上传一个文件，请重新选择。",{exact:true}).waitFor();
  assert.equal(uploadRequests,0);await multiple.dispose();
  const dataTransfer=await page.evaluateHandle(bytes=>{const data=new DataTransfer();data.items.add(new File([new Uint8Array(bytes)],"drop-installer.zip",{type:"application/zip"}));return data;},Array.from(zip));
  await picker.dispatchEvent("dragenter",{dataTransfer});assert.ok((await picker.getAttribute("class")).includes("is-file-dragging"));
  const uploadResponse=page.waitForResponse(response=>response.url().endsWith("/admin/api/website/media")&&response.request().method()==="POST");
  await picker.dispatchEvent("drop",{dataTransfer});await picker.dispatchEvent("drop",{dataTransfer});await dataTransfer.dispose();
  const uploadedBody=await(await uploadResponse).json();assert.equal(uploadedBody.code,0,uploadedBody.message);uploaded=uploadedBody.data;
  await page.waitForFunction(url=>document.querySelector(".product-action-link input")?.value===url,uploaded.url);
  assert.equal(uploadRequests,1);
  assert.equal(await picker.getByRole("alert").count(),0);
  assert.equal(await page.getByLabel("已有文件",{exact:true}).isEnabled(),true);
  assert.ok((await page.getByLabel("已有文件",{exact:true}).locator("option").allTextContents()).some(label=>label.includes("drop-installer.zip")));
  await rows.nth(0).locator(".product-action-link input").fill("");
  await page.getByLabel("已有文件",{exact:true}).selectOption(uploaded.url);
  assert.equal(await rows.nth(0).locator(".product-action-link input").inputValue(),uploaded.url);
  assert.equal(await page.locator(".product-action-picker").count(),0);
  assert.equal(await rows.locator("select").count(),0);
  await page.getByRole("button",{name:"添加按钮",exact:true}).click();
  await rows.nth(2).locator(".product-action-title").fill("购买授权");
  await page.getByRole("button",{name:"添加按钮",exact:true}).click();
  await page.getByRole("button",{name:"删除按钮 4",exact:true}).click();assert.equal(await rows.count(),3);
  await page.locator(".product-actions-editor").scrollIntoViewIfNeeded();
  const source=await rows.nth(1).locator(".product-action-grip").boundingBox();
  const destination=await rows.nth(0).locator(".product-action-grip").boundingBox();
  assert.ok(source&&destination);await page.mouse.move(source.x+source.width/2,source.y+source.height/2);await page.mouse.down();
  await page.mouse.move(destination.x+destination.width/2,destination.y+destination.height/2,{steps:16});await page.mouse.up();
  await page.waitForFunction(()=>document.querySelector(".product-action-title")?.value==="访问产品官网");
  await page.waitForTimeout(300);
  const handle=rows.nth(0).locator(".product-action-grip");await handle.focus();
  await page.keyboard.press("Space");await page.waitForFunction(()=>document.querySelector(".product-action-grip[aria-pressed=true]"));await page.waitForTimeout(100);await page.keyboard.press("ArrowDown");await page.waitForTimeout(250);await page.keyboard.press("Space");
  await page.waitForFunction(()=>document.querySelector(".product-action-title")?.value==="下载 Windows 版");
  await page.waitForTimeout(300);
  await rows.nth(1).locator(".product-action-grip").focus();await page.keyboard.press("Space");await page.waitForFunction(()=>document.querySelector(".product-action-grip[aria-pressed=true]"));await page.waitForTimeout(100);await page.keyboard.press("ArrowUp");await page.waitForTimeout(250);await page.keyboard.press("Space");
  await page.waitForFunction(()=>document.querySelector(".product-action-title")?.value==="访问产品官网");
  await page.locator(".product-actions-editor").screenshot({path:"/tmp/product-actions-admin.png"});
  let saved=await save();assert.equal(saved.actions[0].label,"访问产品官网");assert.equal(saved.actions[1].url,uploaded.url);assert.equal(saved.actions[2].url,"");
  await openEditor();
  await page.getByLabel("产品摘要",{exact:true}).fill("只修改摘要，按钮不受影响");
  saved=await save();assert.equal(saved.actions[0].url,"https://example.com/official");assert.equal(saved.actions[1].url,uploaded.url);
  const createdKey=await admin("/admin/api/website/automation-keys","POST",{name:slug,permissions:["products.read","products.update","products.publish","media.read"]});
  keyInfo=createdKey.keyInfo;secret=createdKey.key;
  let current=await tool("products_get",{slug});assert.equal(current.actions.length,3);
  assert.ok((await tool("media_references",{id:uploaded.id})).some(item=>item.slug===slug));
  for(const width of [1440,390]){
    await page.setViewportSize({width,height:width===390?844:1000});
    await page.goto(`${base}/product/${slug}`,{waitUntil:"networkidle"});
    const links=await page.locator(".detail-actions a").evaluateAll(items=>items.map(item=>({label:item.textContent.trim(),href:item.getAttribute("href"),target:item.target,rel:item.rel})));
    assert.equal(links.length,2);assert.equal(links[0].label,"访问产品官网");assert.equal(links[1].label,"下载 Windows 版");
    assert.equal(links[0].href,"https://example.com/official");assert.equal(links[1].href,uploaded.url);
    assert.ok(links.every(item=>item.target==="_blank"&&item.rel.includes("noopener")&&item.rel.includes("noreferrer")));
    assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false,`Public overflow ${width}`);
    await page.screenshot({path:`/tmp/product-actions-${width}.png`});
  }
  await page.context().route("https://example.com/**",route=>route.fulfill({body:"Official website check"}));
  const popupPending=page.waitForEvent("popup");await page.getByRole("link",{name:"访问产品官网"}).click();
  const popup=await popupPending;await popup.waitForLoadState();assert.equal(popup.url(),"https://example.com/official");await popup.close();
  await page.setViewportSize({width:1440,height:1000});await openEditor();
  await page.setViewportSize({width:390,height:844});await page.locator(".product-actions-editor").scrollIntoViewIfNeeded();
  assert.equal(await page.locator(".product-editor-drawer").evaluate(item=>item.scrollWidth>item.clientWidth),false,"Mobile editor overflow");
  await page.locator(".product-actions-editor").screenshot({path:"/tmp/product-actions-admin-390.png"});
  await page.locator(".product-editor-header").getByRole("button",{name:"关闭编辑器",exact:true}).click();
  current=await tool("products_get",{slug});
  await tool("products_update",{slug,actions:[{label:"暂未开放",url:""}],expectedRevision:current.revision});
  await page.goto(`${base}/product/${slug}`,{waitUntil:"networkidle"});assert.equal(await page.locator(".detail-actions a").count(),0);
  current=await tool("products_get",{slug});await tool("products_update",{slug,actions:[],expectedRevision:current.revision});
  assert.equal((await tool("products_get",{slug})).actions.length,0);
  console.log(JSON.stringify({defaultRows:true,customLabels:true,installerUpload:true,dropUpload:true,invalidAndMultipleDropsRejected:true,duplicateDropGuard:true,emptyLibraryFeedback:true,uploadedFileImmediatelySelectable:true,pointerDrag:true,keyboardSort:true,deleteRow:true,compactColumns:true,blankHidden:true,newWindow:true,unrelatedSavePreservesButtons:true,mcpReadUpdateClear:true,responsive:[1440,390]}));
}finally{
  try{
    if(product)await admin(`/admin/api/website/products/${product.id}`,"DELETE");
    if(uploaded)await admin(`/admin/api/website/media/${uploaded.id}`,"DELETE");
    if(keyInfo){await admin(`/admin/api/website/automation-keys/${keyInfo.id}/status`,"PATCH",{enabled:false});await admin(`/admin/api/website/automation-keys/${keyInfo.id}`,"DELETE");}
  }finally{await browser.close();}
}

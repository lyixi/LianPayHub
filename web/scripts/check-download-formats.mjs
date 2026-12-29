import {chromium} from "playwright";
import {createHash} from "node:crypto";
import assert from "node:assert/strict";

const base=process.env.CHECK_BASE_URL || "http://127.0.0.1:8888";
const browser=await chromium.launch({headless:true});
const page=await browser.newPage({viewport:{width:1440,height:1000}});
page.setDefaultTimeout(15000);
const slug=`formats-check-${Date.now()}`;
const uploaded=[];
let token,product;
async function admin(path,method="GET",data){const response=await page.request.fetch(`${base}${path}`,{method,headers:{Authorization:`Bearer ${token}`},data});const body=await response.json();assert.equal(body.code,0,body.message);return body.data;}
async function receiveUpload(pending,bytes){const body=await(await pending).json();assert.equal(body.code,0,body.message);uploaded.push(body.data);assert.equal(body.data.sha256,createHash("sha256").update(bytes).digest("hex"));return body.data;}
function pendingUpload(){return page.waitForResponse(response=>response.url().endsWith("/admin/api/website/media")&&response.request().method()==="POST");}
try{
  await page.goto(`${base}/admin/`,{waitUntil:"networkidle"});await page.getByRole("button",{name:"验证并进入"}).click();await page.locator(".admin-shell").waitFor();token=await page.evaluate(()=>localStorage.getItem("websiteAdminToken"));
  const formats=await admin("/admin/api/website/media/formats");
  const expected=[".rar",".apkx",".appxbundle",".msi",".deb",".rpm",".appimage",".flatpak",".flatpakref",".snap",".tar.gz",".tar.xz",".tar.bz2",".tar.zst",".run",".bin",".sh",".apk"];
  for(const ext of expected)assert.ok(formats.downloadExtensions.includes(ext),ext);
  product=await admin("/admin/api/website/products","POST",{slug,name:"跨平台安装包验收",tagline:"自定义下载入口",sortOrder:-999});
  await page.getByRole("button",{name:"产品管理",exact:true}).click();await page.reload({waitUntil:"networkidle"});
  await page.getByRole("button",{name:"产品管理",exact:true}).click();await page.locator(".product-admin-row").filter({hasText:slug}).getByRole("button",{name:"编辑",exact:true}).click();
  let rows=page.locator(".product-action-row");await rows.nth(0).getByRole("button",{name:"选择按钮 1 的文件",exact:true}).click();
  const fileInput=page.getByLabel("上传按钮 1 的文件",{exact:true});assert.equal(await fileInput.getAttribute("accept"),formats.downloadExtensions.join(","));
  const zip=Buffer.from([0x50,0x4B,3,4,0,0,0,0]);let pending=pendingUpload();
  await fileInput.setInputFiles({name:"desktop.APPXBundle",mimeType:"application/octet-stream",buffer:zip});
  const windows=await receiveUpload(pending,zip);await page.waitForFunction(url=>document.querySelector(".product-action-link input")?.value===url,windows.url);
  await page.getByRole("button",{name:"收起文件选择",exact:true}).click();
  await rows.nth(1).locator(".product-action-title").fill("下载 Ubuntu");
  await rows.nth(1).getByRole("button",{name:"选择按钮 2 的文件",exact:true}).click();
  const deb=Buffer.from("!<arch>\n");const transfer=await page.evaluateHandle(bytes=>{const dt=new DataTransfer();dt.items.add(new File([new Uint8Array(bytes)],"ubuntu.deb",{type:"application/octet-stream"}));return dt;},Array.from(deb));
  pending=pendingUpload();await page.locator(".product-action-picker").dispatchEvent("drop",{dataTransfer:transfer});await transfer.dispose();
  const linux=await receiveUpload(pending,deb);await page.waitForFunction(url=>document.querySelectorAll(".product-action-link input")[1]?.value===url,linux.url);
  await page.getByRole("button",{name:"收起文件选择",exact:true}).click();
  await page.getByRole("button",{name:"添加按钮",exact:true}).click();
  await rows.nth(2).locator(".product-action-title").fill("RAR 压缩包");await rows.nth(2).getByRole("button",{name:"选择按钮 3 的文件",exact:true}).click();
  const rar=Buffer.from([0x52,0x61,0x72,0x21,0x1A,7,1,0]);pending=pendingUpload();
  await page.getByLabel("上传按钮 3 的文件",{exact:true}).setInputFiles({name:"portable.rar",mimeType:"application/octet-stream",buffer:rar});
  const archive=await receiveUpload(pending,rar);await page.waitForFunction(url=>document.querySelectorAll(".product-action-link input")[2]?.value===url,archive.url);
  await rows.nth(2).locator(".product-action-link input").fill("");await page.getByLabel("已有文件",{exact:true}).selectOption(archive.url);
  await page.locator(".product-actions-editor").screenshot({path:"/tmp/product-cross-platform-packages.png"});
  const save=page.waitForResponse(response=>response.url().endsWith(`/admin/api/website/products/${product.id}`)&&response.request().method()==="PUT");
  await page.locator(".product-editor-header").getByRole("button",{name:"发布",exact:true}).click();assert.equal((await(await save).json()).code,0);
  await page.goto(`${base}/product/${slug}`,{waitUntil:"networkidle"});
  assert.deepEqual(await page.locator(".detail-actions a").evaluateAll(items=>items.map(item=>item.getAttribute("href"))),[windows.url,linux.url,archive.url]);
  for(const item of uploaded){const response=await page.request.get(`${base}${item.url}`);assert.ok(response.ok());assert.equal(createHash("sha256").update(await response.body()).digest("hex"),item.sha256);}
  console.log(JSON.stringify({serverFormats:expected,uiUsesServerCatalog:true,appxBundleUpload:true,linuxDebDrop:true,rarUploadAndSelection:true,downloadHashesMatch:true,publicButtons:true}));
}finally{
  try{if(product)await admin(`/admin/api/website/products/${product.id}`,"DELETE");for(const item of uploaded)await admin(`/admin/api/website/media/${item.id}`,"DELETE");}finally{await browser.close();}
}

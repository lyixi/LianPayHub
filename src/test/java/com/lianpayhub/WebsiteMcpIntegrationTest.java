package com.lianpayhub;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lianpayhub.service.website.*;
import java.io.ByteArrayOutputStream;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@MySqlIntegrationTest
@SpringBootTest(properties={"spring.main.banner-mode=off","logging.level.root=WARN"})
@AutoConfigureMockMvc
class WebsiteMcpIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired WebsiteAutomationKeyService keys;
    @Autowired WebsiteContentService content;
    @Autowired JdbcTemplate jdbc;

    private String key(Collection<String> permissions,Collection<String> scopes){return (String)keys.create("MCP integration",permissions,scopes,null).get("key");}
    private ObjectNode args(Object... fields){ObjectNode n=mapper.createObjectNode();for(int i=0;i<fields.length;i+=2)n.set((String)fields[i],mapper.valueToTree(fields[i+1]));return n;}
    private JsonNode rpc(String secret,String method,ObjectNode params) throws Exception {
        ObjectNode body=args("jsonrpc","2.0","id",1,"method",method,"params",params);
        return mapper.readTree(mvc.perform(post("/mcp/website").header("Authorization","Bearer "+secret).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(body))).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
    }
    private JsonNode call(String secret,String name,ObjectNode input)throws Exception {
        if(WebsiteMcpGuardService.writes(name)&&!input.has("idempotencyKey"))input.put("idempotencyKey",UUID.randomUUID().toString());
        JsonNode response=rpc(secret,"tools/call",args("name",name,"arguments",input));
        assertFalse(response.path("result").path("isError").asBoolean(),response.toString());assertFalse(response.has("error"),response.toString());
        return response.path("result").path("structuredContent").path("data");
    }
    private void denied(String secret,String name,ObjectNode input,int code)throws Exception {
        if(WebsiteMcpGuardService.writes(name)&&!input.has("idempotencyKey"))input.put("idempotencyKey",UUID.randomUUID().toString());
        JsonNode response=rpc(secret,"tools/call",args("name",name,"arguments",input));
        assertTrue(response.path("result").path("isError").asBoolean(),response.toString());assertEquals(code,response.at("/result/structuredContent/code").asInt());
    }
    private ObjectNode target(String secret,String tool,String slug)throws Exception {
        JsonNode current=call(secret,tool+"_get",args("slug",slug));return args("slug",slug,"expectedRevision",current.path("revision").asText());
    }
    private ObjectNode mediaTarget(String secret,long id)throws Exception {return args("id",id,"expectedRevision",call(secret,"media_get",args("id",id)).path("revision").asText());}

    @Test void redirectToolsRespectPermissionsAndShareTheLiveRules() throws Exception {
        String read = key(Collections.singletonList("redirects.read"), null);
        String write = key(Arrays.asList("redirects.read","redirects.create","redirects.update","redirects.delete"), null);
        JsonNode advertised = rpc(read,"tools/list",args()).at("/result/tools");
        assertTrue(advertised.toString().contains("redirects_list"));
        assertFalse(advertised.toString().contains("redirects_create"));
        JsonNode all = rpc(write,"tools/list",args()).at("/result/tools");
        assertTrue(all.toString().contains("redirects_update"));
        ObjectNode create = args("sourceUrl","/legacy-mcp?type=productinfo&S_id=100","targetUrl","/product/writing-world",
                "enabled",false,"idempotencyKey","legacy-mcp-rule");
        denied(read,"redirects_create",create,403);
        JsonNode staged = call(write,"redirects_create",create);
        long id = staged.path("id").asLong();
        assertFalse(staged.path("enabled").asBoolean());
        assertEquals(id,call(write,"redirects_create",create).path("id").asLong());
        assertEquals(id,call(read,"redirects_list",args("page",0,"size",10)).get(0).path("id").asLong());
        JsonNode fetched = call(read,"redirects_get",args("id",id));
        String firstRevision = fetched.path("revision").asText();
        assertFalse(firstRevision.isEmpty());
        JsonNode enabled = call(write,"redirects_update",args("id",id,"expectedRevision",firstRevision,"enabled",true));
        assertEquals("/product/writing-world",enabled.path("targetUrl").asText());
        denied(write,"redirects_update",args("id",id,"expectedRevision",firstRevision,"statusCode",302),409);
        mvc.perform(get("/legacy-mcp?S_id=100&type=productinfo")).andExpect(status().isMovedPermanently())
                .andExpect(header().string("Location","/product/writing-world"));
        call(write,"redirects_delete",args("id",id,"expectedRevision",enabled.path("revision").asText()));
        denied(read,"redirects_get",args("id",id),404);
    }

    @Test void crossPlatformDownloadsCanBeDiscoveredUploadedAndReleased() throws Exception {
        String secret=key(WebsiteAutomationKeyService.PERMISSIONS,null);
        JsonNode formats=call(secret,"media_formats",args());
        for(String extension:Arrays.asList(".rar",".apkx",".appxbundle",".deb",".rpm",".appimage",".flatpak",".snap",".tar.gz",".tar.xz",".tar.bz2",".tar.zst"))
            assertTrue(formats.path("downloadExtensions").toString().contains("\""+extension+"\""),extension);
        call(secret,"products_create",args("slug","mcp-cross-platform","name","Cross platform","tagline","test"));
        Map<String,byte[]> packages=new LinkedHashMap<>();
        packages.put("windows.appxbundle",new byte[]{0x50,0x4B,0x03,0x04,0,0,0,0});
        packages.put("android.apkx",new byte[]{0x50,0x4B,0x03,0x04,0,0,0,0});
        packages.put("archive.rar",new byte[]{0x52,0x61,0x72,0x21,0x1A,0x07,0x01,0});
        packages.put("alpine.apk",new byte[]{0x1F,(byte)0x8B,8,0});
        packages.put("ubuntu.deb","!<arch>\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        packages.put("fedora.rpm",new byte[]{(byte)0xED,(byte)0xAB,(byte)0xEE,(byte)0xDB});
        packages.put("linux.AppImage",new byte[]{0x7F,0x45,0x4C,0x46,2,1,1,0});
        packages.put("linux.snap",new byte[]{0x68,0x73,0x71,0x73});
        packages.put("linux.flatpak",new byte[]{1,2,3,4});
        packages.put("portable.tar.gz",new byte[]{0x1F,(byte)0x8B,8,0});
        packages.put("portable.tar.xz",new byte[]{(byte)0xFD,0x37,0x7A,0x58,0x5A,0});
        int version=0;
        for(Map.Entry<String,byte[]> entry:packages.entrySet()){
            JsonNode uploaded=call(secret,"media_upload",args("fileName",entry.getKey(),"contentType","application/octet-stream","dataBase64",Base64.getEncoder().encodeToString(entry.getValue())));
            long mediaId=uploaded.path("id").asLong();assertEquals(entry.getKey(),uploaded.path("fileName").asText());
            if(entry.getKey().contains(".tar."))assertTrue(uploaded.path("url").asText().endsWith(entry.getKey().substring(entry.getKey().indexOf('.'))));
            long releaseId=call(secret,"releases_create",args("slug","mcp-cross-platform","channel","desktop","version","1.0."+version++,"mediaId",mediaId,"sha256",uploaded.path("sha256").asText())).path("id").asLong();
            JsonNode product=call(secret,"products_get",args("slug","mcp-cross-platform"));
            JsonNode active=call(secret,"releases_activate",args("slug","mcp-cross-platform","id",releaseId,"expectedRevision",product.path("revision").asText()));
            assertEquals(uploaded.path("url").asText(),active.at("/actions/0/url").asText());
            call(secret,"releases_deactivate",args("slug","mcp-cross-platform","id",releaseId,"expectedRevision",active.path("revision").asText()));
            JsonNode release=call(secret,"releases_get",args("slug","mcp-cross-platform","id",releaseId));
            call(secret,"releases_delete",args("slug","mcp-cross-platform","id",releaseId,"expectedRevision",release.path("revision").asText()));
            call(secret,"media_delete",mediaTarget(secret,mediaId));
        }
        JsonNode session=call(secret,"media_upload_start",args("fileName","chunked.apks","contentType","application/octet-stream","sizeBytes",8));
        String uploadId=session.path("uploadId").asText();
        call(secret,"media_upload_chunk",args("uploadId",uploadId,"offset",0,"dataBase64",Base64.getEncoder().encodeToString(packages.get("android.apkx"))));
        JsonNode finished=call(secret,"media_upload_finish",args("uploadId",uploadId));
        assertTrue(finished.path("url").asText().endsWith(".apks"));call(secret,"media_delete",mediaTarget(secret,finished.path("id").asLong()));
        call(secret,"products_delete",target(secret,"products","mcp-cross-platform"));
    }

    @Test void descriptionsCanBeClearedWithoutChangingIdentity() throws Exception {
        String secret=key(WebsiteAutomationKeyService.PERMISSIONS,null);
        JsonNode created=call(secret,"products_create",args("slug","mcp-empty-copy","name","Optional copy"));
        assertEquals("",created.path("tagline").asText());
        JsonNode updated=call(secret,"products_update",target(secret,"products","mcp-empty-copy").put("tagline","   ").put("summary","").put("content",""));
        assertEquals("",updated.path("tagline").asText());
        assertEquals("Optional copy",updated.path("name").asText());
        call(secret,"products_delete",target(secret,"products","mcp-empty-copy"));
        JsonNode before=call(secret,"site_read",args());
        ObjectNode clear=args("expectedRevision",before.path("revision").asText(),"heroTitle","","heroDescription","","productsIntro","","companyDescription","","contactDescription","");
        JsonNode blank=call(secret,"site_update",clear);
        assertEquals("",blank.path("heroTitle").asText());assertEquals("",blank.path("heroDescription").asText());
        ObjectNode restore=args("expectedRevision",blank.path("revision").asText());
        for(String field:Arrays.asList("heroTitle","heroDescription","productsIntro","companyDescription","contactDescription"))restore.set(field,before.path(field));
        call(secret,"site_update",restore);
    }

    @Test void productButtonsAreTypedSafeOrderedAndPreserved() throws Exception {
        String secret=key(WebsiteAutomationKeyService.PERMISSIONS,null);
        List<ObjectNode> actions=Arrays.asList(args("label","下载安装包","url",""),args("label","查看官网","url","https://example.com/site"));
        JsonNode product=call(secret,"products_create",args("slug","mcp-buttons","name","Buttons","tagline","test","actions",actions));
        assertEquals(2,product.path("actions").size());
        product=call(secret,"products_update",target(secret,"products","mcp-buttons").put("summary","only change summary"));
        assertEquals("查看官网",product.at("/actions/1/label").asText());
        ObjectNode invalid=target(secret,"products","mcp-buttons");invalid.set("actions",mapper.valueToTree(Arrays.asList(args("label","bad","url","javascript:alert(1)"))));
        denied(secret,"products_update",invalid,400);
        assertEquals(2,call(secret,"products_get",args("slug","mcp-buttons")).path("actions").size());
        ObjectNode malformedArgs=target(secret,"products","mcp-buttons").put("actions","wrong").put("idempotencyKey",UUID.randomUUID().toString());
        ObjectNode malformedBody=args("jsonrpc","2.0","id",1,"method","tools/call","params",args("name","products_update","arguments",malformedArgs));
        mvc.perform(post("/mcp/website").header("Authorization","Bearer "+secret).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(malformedBody))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value(-32602));
        call(secret,"products_publish",target(secret,"products","mcp-buttons").put("status","PUBLISHED"));
        String page=mvc.perform(get("/product/mcp-buttons")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(page.contains("https://example.com/site"));assertTrue(page.contains("target=\"_blank\""));
        JsonNode publicProduct=mapper.readTree(mvc.perform(get("/api/site/v1/products/mcp-buttons")).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
        assertEquals("查看官网",publicProduct.at("/data/actions/1/label").asText());
        ObjectNode clear=target(secret,"products","mcp-buttons");clear.set("actions",mapper.createArrayNode());
        assertEquals(0,call(secret,"products_update",clear).path("actions").size());
        call(secret,"products_publish",target(secret,"products","mcp-buttons").put("status","DRAFT"));
        call(secret,"products_delete",target(secret,"products","mcp-buttons"));
    }

    @Test void concurrentRetriesConflictsPermissionsAndReconciliation() throws Exception {
        String secret=key(WebsiteAutomationKeyService.PERMISSIONS,null);
        ObjectNode create=args("slug","mcp-retry","category","测试","title","事务重试","content","# 标题","contentFormat","MARKDOWN","idempotencyKey","same-create","runId","run-123","sourceRevision","git123","changeReason","integration");
        ExecutorService executor=Executors.newFixedThreadPool(3);
        try{
            List<Future<JsonNode>> requests=new ArrayList<Future<JsonNode>>();
            for(int i=0;i<3;i++)requests.add(executor.submit(()->call(secret,"articles_create",create.deepCopy())));
            long id=requests.get(0).get(60,TimeUnit.SECONDS).path("id").asLong();
            for(Future<JsonNode> response:requests)assertEquals(id,response.get(60,TimeUnit.SECONDS).path("id").asLong());
        }finally{executor.shutdownNow();}
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM website_article WHERE slug='mcp-retry'",Integer.class));
        denied(secret,"articles_create",create.deepCopy().put("title","different"),409);
        JsonNode reconciled=call(secret,"operations_get",args("operationKey","same-create"));assertEquals("SUCCEEDED",reconciled.path("state").asText());
        ObjectNode stale=target(secret,"articles","mcp-retry");
        call(secret,"articles_update",stale.deepCopy().put("title","新标题"));
        denied(secret,"articles_update",stale.deepCopy().put("title","覆盖并发修改"),409);
        String restricted=key(Arrays.asList("articles.read"),null);
        denied(restricted,"articles_delete",target(secret,"articles","mcp-retry"),403);
        assertEquals("NOT_FOUND",call(restricted,"operations_get",args("operationKey","same-create")).path("state").asText());
        JsonNode audit=call(secret,"audit_list",args("runId","run-123","size",100));assertEquals(4,audit.size());
        assertEquals(1,call(secret,"audit_list",args("runId","run-123","failuresOnly",true)).size());
        assertTrue(audit.toString().contains("git123"));assertTrue(audit.toString().contains("integration"));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM website_automation_call WHERE run_id='run-123' AND replayed=b'1'",Integer.class));
        call(secret,"articles_delete",target(secret,"articles","mcp-retry"));
    }

    @Test void releasesCanActivateRollbackWithdrawAndProtectFiles() throws Exception {
        String secret=key(WebsiteAutomationKeyService.PERMISSIONS,null);
        call(secret,"products_create",args("slug","mcp-package","name","MCP product","tagline","test","actions",Arrays.asList(args("label","下载 Windows","url","","channel","windows-x64"),args("label","访问官网","url","https://example.com/official"))));
        byte[] zip;
        try(ByteArrayOutputStream bytes=new ByteArrayOutputStream();ZipOutputStream archive=new ZipOutputStream(bytes)){
            archive.putNextEntry(new ZipEntry("readme.txt"));archive.write("installer test".getBytes(java.nio.charset.StandardCharsets.UTF_8));archive.closeEntry();archive.finish();zip=bytes.toByteArray();
        }
        JsonNode uploaded=call(secret,"media_upload",args("fileName","test.zip","contentType","application/zip","dataBase64",Base64.getEncoder().encodeToString(zip)));
        long mediaId=uploaded.path("id").asLong();assertEquals(64,uploaded.path("sha256").asText().length());
        denied(secret,"products_update",target(secret,"products","mcp-package").put("iconUrl",uploaded.path("url").asText()),400);
        long[] ids=new long[2];
        for(int i=0;i<2;i++)ids[i]=call(secret,"releases_create",args("slug","mcp-package","channel","windows-x64","version","1.0."+i,"mediaId",mediaId,"sha256",uploaded.path("sha256").asText())).path("id").asLong();
        denied(secret,"releases_create",args("slug","mcp-package","channel","android","version","1","mediaId",mediaId,"sha256","wrong"),400);
        call(secret,"products_publish",target(secret,"products","mcp-package").put("status","PUBLISHED"));
        for(long releaseId:new long[]{ids[0],ids[1],ids[0]}){
            JsonNode product=call(secret,"products_get",args("slug","mcp-package"));
            JsonNode activated=call(secret,"releases_activate",args("slug","mcp-package","id",releaseId,"expectedRevision",product.path("revision").asText()));
            assertEquals(uploaded.path("url").asText(),activated.path("downloadUrl").asText());
            assertEquals(releaseId,activated.path("release").path("id").asLong());
            assertEquals(2,activated.path("actions").size());
            assertEquals("下载 Windows",activated.at("/actions/0/label").asText());
            assertEquals(uploaded.path("url").asText(),activated.at("/actions/0/url").asText());
            assertEquals("https://example.com/official",activated.at("/actions/1/url").asText());
        }
        assertEquals(2,call(secret,"releases_list",args("slug","mcp-package")).size());
        assertTrue(call(secret,"media_references",args("id",mediaId)).size()>=3);
        denied(secret,"media_delete",mediaTarget(secret,mediaId),409);
        JsonNode active=call(secret,"releases_get",args("slug","mcp-package","id",ids[0]));
        denied(secret,"releases_delete",args("slug","mcp-package","id",ids[0],"expectedRevision",active.path("revision").asText()),409);
        JsonNode current=call(secret,"products_get",args("slug","mcp-package"));
        call(secret,"releases_deactivate",args("slug","mcp-package","id",ids[0],"expectedRevision",current.path("revision").asText()));
        assertEquals("",call(secret,"products_get",args("slug","mcp-package")).path("downloadUrl").asText());
        assertEquals("",call(secret,"products_get",args("slug","mcp-package")).at("/actions/0/url").asText());
        assertEquals("https://example.com/official",call(secret,"products_get",args("slug","mcp-package")).at("/actions/1/url").asText());
        for(long id:ids){JsonNode record=call(secret,"releases_get",args("slug","mcp-package","id",id));call(secret,"releases_delete",args("slug","mcp-package","id",id,"expectedRevision",record.path("revision").asText()));}
        call(secret,"media_delete",mediaTarget(secret,mediaId));
        call(secret,"products_publish",target(secret,"products","mcp-package").put("status","DRAFT"));
        call(secret,"products_delete",target(secret,"products","mcp-package"));
    }

    @Test void productScopedKeysCannotReadOrDeleteOtherMedia()throws Exception{
        String admin=key(WebsiteAutomationKeyService.PERMISSIONS,null);
        call(admin,"products_create",args("slug","mcp-scope-a","name","Scope A","tagline","test"));
        call(admin,"products_create",args("slug","mcp-scope-b","name","Scope B","tagline","test"));
        String scoped=key(Arrays.asList("products.read","products.update","media.read","media.upload","media.delete","releases.read"),Arrays.asList("mcp-scope-a"));
        assertEquals(1,call(scoped,"products_list",args()).size());
        denied(scoped,"products_get",args("slug","mcp-scope-b"),403);
        String png="iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=";
        JsonNode foreign=call(admin,"media_upload",args("fileName","other.png","contentType","image/png","dataBase64",png,"productSlug","mcp-scope-b"));
        long foreignId=foreign.path("id").asLong();
        denied(scoped,"products_update",target(scoped,"products","mcp-scope-a").put("iconUrl",foreign.path("url").asText()),403);
        denied(scoped,"media_get",args("id",foreignId),403);
        denied(scoped,"media_delete",args("id",foreignId,"expectedRevision",foreign.path("revision").asText()),403);
        JsonNode own=call(scoped,"media_upload",args("fileName","own.png","contentType","image/png","dataBase64",png,"productSlug","mcp-scope-a"));
        assertEquals(1,call(scoped,"media_list",args()).size());
        call(scoped,"media_delete",mediaTarget(scoped,own.path("id").asLong()));
        call(admin,"media_delete",mediaTarget(admin,foreignId));
        call(admin,"products_delete",target(admin,"products","mcp-scope-a"));
        call(admin,"products_delete",target(admin,"products","mcp-scope-b"));
    }

    @Test void productIconsCanBeUploadedSetReadReplacedAndRemoved()throws Exception{
        String secret=key(WebsiteAutomationKeyService.PERMISSIONS,null);
        String slug="mcp-icon";
        JsonNode draft=call(secret,"products_create",args("slug",slug,"name","图标测试","tagline","可选图标"));
        assertTrue(draft.path("iconUrl").isNull());
        JsonNode tools=rpc(secret,"tools/list",args()).at("/result/tools");
        boolean documented=false;
        for(JsonNode tool:tools)if("products_update".equals(tool.path("name").asText()))documented=tool.at("/inputSchema/properties/iconUrl/description").asText().contains("图标");
        assertTrue(documented);
        String png="iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=";
        JsonNode logo=call(secret,"media_upload",args("fileName","logo.png","contentType","image/png","dataBase64",png));
        JsonNode replacement=call(secret,"media_upload",args("fileName","replacement.png","contentType","image/png","dataBase64",png));
        String url=logo.path("url").asText();long logoId=logo.path("id").asLong();
        JsonNode createdWithIcon=call(secret,"products_create",args("slug","mcp-icon-created","name","创建时设置图标","tagline","测试","iconUrl",url));
        assertEquals(url,createdWithIcon.path("iconUrl").asText());
        call(secret,"products_delete",target(secret,"products","mcp-icon-created"));
        JsonNode set=call(secret,"products_update",target(secret,"products",slug).put("iconUrl",url));
        assertEquals(url,set.path("iconUrl").asText());assertTrue(set.path("coverUrl").isNull());
        assertEquals(url,call(secret,"products_list",args("size",100)).findValues("iconUrl").stream().filter(value->url.equals(value.asText())).findFirst().get().asText());
        call(secret,"products_update",target(secret,"products",slug).put("summary","与图标无关的修改"));
        assertEquals(url,call(secret,"products_get",args("slug",slug)).path("iconUrl").asText());
        assertTrue(call(secret,"media_references",args("id",logoId)).toString().contains(slug));
        denied(secret,"media_delete",mediaTarget(secret,logoId),409);
        denied(secret,"products_update",target(secret,"products",slug).put("iconUrl","javascript:alert(1)"),400);
        denied(secret,"products_update",target(secret,"products",slug).put("iconUrl","/storage/missing-logo.png"),400);
        assertEquals(url,call(secret,"products_get",args("slug",slug)).path("iconUrl").asText());
        call(secret,"products_publish",target(secret,"products",slug).put("status","PUBLISHED"));
        mvc.perform(get("/api/site/v1/products/"+slug)).andExpect(status().isOk()).andExpect(jsonPath("$.data.iconUrl").value(url));
        String readOnly=key(Arrays.asList("products.read"),null);
        denied(readOnly,"products_update",target(secret,"products",slug).put("iconUrl",""),403);
        String noPublish=key(Arrays.asList("products.read","products.update"),null);
        denied(noPublish,"products_update",target(secret,"products",slug).put("iconUrl",""),403);
        call(secret,"products_update",target(secret,"products",slug).put("iconUrl",replacement.path("url").asText()));
        assertTrue(call(secret,"media_references",args("id",logoId)).isEmpty());
        call(secret,"media_delete",mediaTarget(secret,logoId));
        call(secret,"products_update",target(secret,"products",slug).put("iconUrl",""));
        mvc.perform(get("/api/site/v1/products/"+slug)).andExpect(status().isOk()).andExpect(jsonPath("$.data.iconUrl").isEmpty());
        call(secret,"media_delete",mediaTarget(secret,replacement.path("id").asLong()));
        call(secret,"products_publish",target(secret,"products",slug).put("status","DRAFT"));
        call(secret,"products_delete",target(secret,"products",slug));
    }

    @Test void leadsPaginationSiteSettingsAndChunkRecovery()throws Exception{
        String secret=key(WebsiteAutomationKeyService.PERMISSIONS,null);
        long id=content.createLead("客户","test@example.com","咨询","内容").getId();
        JsonNode lead=call(secret,"leads_get",args("id",id));
        call(secret,"leads_update",args("id",id,"status","PROCESSING","expectedRevision",lead.path("revision").asText()));
        assertEquals(1,call(secret,"leads_list",args("size",1)).size());
        JsonNode site=call(secret,"site_read",args());
        call(secret,"site_update",args("expectedRevision",site.path("revision").asText(),"footerCopyright","MCP footer"));
        assertEquals("MCP footer",call(secret,"site_read",args()).path("footerCopyright").asText());
        JsonNode start=call(secret,"media_upload_start",args("fileName","resume.zip","contentType","application/zip","sizeBytes",10));String uploadId=start.path("uploadId").asText();
        denied(secret,"media_upload_finish",args("uploadId",uploadId),400);
        assertEquals(0,call(secret,"media_upload_status",args("uploadId",uploadId)).path("offset").asLong());
        call(secret,"media_upload_chunk",args("uploadId",uploadId,"offset",0,"dataBase64",Base64.getEncoder().encodeToString(new byte[5])));
        assertEquals(5,call(secret,"media_upload_status",args("uploadId",uploadId)).path("offset").asLong());
        call(secret,"media_upload_cancel",args("uploadId",uploadId));
        mvc.perform(post("/mcp/website").contentType(MediaType.APPLICATION_JSON).content("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}")).andExpect(status().isUnauthorized());
        mvc.perform(get("/mcp/website")).andExpect(status().isMethodNotAllowed());
        mvc.perform(get("/automation/website/openapi.json")).andExpect(status().isNotFound());
    }
}

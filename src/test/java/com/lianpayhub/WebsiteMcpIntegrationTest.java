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
        call(secret,"products_create",args("slug","mcp-package","name","MCP product","tagline","test"));
        byte[] zip;
        try(ByteArrayOutputStream bytes=new ByteArrayOutputStream();ZipOutputStream archive=new ZipOutputStream(bytes)){
            archive.putNextEntry(new ZipEntry("readme.txt"));archive.write("installer test".getBytes(java.nio.charset.StandardCharsets.UTF_8));archive.closeEntry();archive.finish();zip=bytes.toByteArray();
        }
        JsonNode uploaded=call(secret,"media_upload",args("fileName","test.zip","contentType","application/zip","dataBase64",Base64.getEncoder().encodeToString(zip)));
        long mediaId=uploaded.path("id").asLong();assertEquals(64,uploaded.path("sha256").asText().length());
        long[] ids=new long[2];
        for(int i=0;i<2;i++)ids[i]=call(secret,"releases_create",args("slug","mcp-package","channel","windows-x64","version","1.0."+i,"mediaId",mediaId,"sha256",uploaded.path("sha256").asText())).path("id").asLong();
        denied(secret,"releases_create",args("slug","mcp-package","channel","android","version","1","mediaId",mediaId,"sha256","wrong"),400);
        call(secret,"products_publish",target(secret,"products","mcp-package").put("status","PUBLISHED"));
        for(long releaseId:new long[]{ids[0],ids[1],ids[0]}){
            JsonNode product=call(secret,"products_get",args("slug","mcp-package"));
            JsonNode activated=call(secret,"releases_activate",args("slug","mcp-package","id",releaseId,"expectedRevision",product.path("revision").asText()));
            assertEquals(uploaded.path("url").asText(),activated.path("downloadUrl").asText());
            assertEquals(releaseId,activated.path("release").path("id").asLong());
        }
        assertEquals(2,call(secret,"releases_list",args("slug","mcp-package")).size());
        assertTrue(call(secret,"media_references",args("id",mediaId)).size()>=3);
        denied(secret,"media_delete",mediaTarget(secret,mediaId),409);
        JsonNode active=call(secret,"releases_get",args("slug","mcp-package","id",ids[0]));
        denied(secret,"releases_delete",args("slug","mcp-package","id",ids[0],"expectedRevision",active.path("revision").asText()),409);
        JsonNode current=call(secret,"products_get",args("slug","mcp-package"));
        call(secret,"releases_deactivate",args("slug","mcp-package","id",ids[0],"expectedRevision",current.path("revision").asText()));
        assertEquals("",call(secret,"products_get",args("slug","mcp-package")).path("downloadUrl").asText());
        for(long id:ids){JsonNode record=call(secret,"releases_get",args("slug","mcp-package","id",id));call(secret,"releases_delete",args("slug","mcp-package","id",id,"expectedRevision",record.path("revision").asText()));}
        call(secret,"media_delete",mediaTarget(secret,mediaId));
        call(secret,"products_publish",target(secret,"products","mcp-package").put("status","DRAFT"));
        call(secret,"products_delete",target(secret,"products","mcp-package"));
    }

    @Test void productScopedKeysCannotReadOrDeleteOtherMedia()throws Exception{
        String admin=key(WebsiteAutomationKeyService.PERMISSIONS,null);
        call(admin,"products_create",args("slug","mcp-scope-a","name","Scope A","tagline","test"));
        call(admin,"products_create",args("slug","mcp-scope-b","name","Scope B","tagline","test"));
        String scoped=key(Arrays.asList("products.read","media.read","media.upload","media.delete","releases.read"),Arrays.asList("mcp-scope-a"));
        assertEquals(1,call(scoped,"products_list",args()).size());
        denied(scoped,"products_get",args("slug","mcp-scope-b"),403);
        String png="iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=";
        JsonNode foreign=call(admin,"media_upload",args("fileName","other.png","contentType","image/png","dataBase64",png,"productSlug","mcp-scope-b"));
        long foreignId=foreign.path("id").asLong();
        denied(scoped,"media_get",args("id",foreignId),403);
        denied(scoped,"media_delete",args("id",foreignId,"expectedRevision",foreign.path("revision").asText()),403);
        JsonNode own=call(scoped,"media_upload",args("fileName","own.png","contentType","image/png","dataBase64",png,"productSlug","mcp-scope-a"));
        assertEquals(1,call(scoped,"media_list",args()).size());
        call(scoped,"media_delete",mediaTarget(scoped,own.path("id").asLong()));
        call(admin,"media_delete",mediaTarget(admin,foreignId));
        call(admin,"products_delete",target(admin,"products","mcp-scope-a"));
        call(admin,"products_delete",target(admin,"products","mcp-scope-b"));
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

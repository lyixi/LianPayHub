package com.lianpayhub.web.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.website.ContentStatus;
import com.lianpayhub.service.website.WebsiteAutomationKeyService;
import com.lianpayhub.service.website.WebsiteAutomationKeyService.Key;
import com.lianpayhub.service.website.WebsiteMcpUploadService;
import com.lianpayhub.service.website.WebsiteMcpGuardService;
import com.lianpayhub.service.website.WebsiteMcpExtraService;
import com.lianpayhub.web.admin.AdminWebsiteController;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/mcp/website")
public class WebsiteMcpController {
    private static final String PROTOCOL = "2025-03-26";
    private final WebsiteAutomationKeyService keys;
    private final WebsiteAutomationController operations;
    private final WebsiteMcpUploadService uploads;
    private final ObjectMapper mapper;
    private final WebsiteMcpGuardService guard;
    private final WebsiteMcpExtraService extra;
    private final jakarta.validation.Validator validator;

    public WebsiteMcpController(WebsiteAutomationKeyService keys, WebsiteAutomationController operations, WebsiteMcpUploadService uploads, ObjectMapper mapper, WebsiteMcpGuardService guard, WebsiteMcpExtraService extra, jakarta.validation.Validator validator) {
        this.keys = keys; this.operations = operations; this.uploads = uploads; this.mapper = mapper; this.guard=guard; this.extra=extra; this.validator=validator;
    }

    @GetMapping public ResponseEntity<Void> get() { return ResponseEntity.status(405).header("Allow","POST").build(); }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Object> post(@RequestBody Map<String, Object> rpc, HttpServletRequest request) {
        Object id = rpc.get("id");
        String method = rpc.get("method") instanceof String ? (String) rpc.get("method") : "";
        String requestId = UUID.randomUUID().toString();
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Request-Id", requestId);
        headers.set("MCP-Protocol-Version", PROTOCOL);
        long start = System.nanoTime();
        Key key = null;
        String action = method;
        int auditStatus = 200;
        String idem=null, runId=null, sourceRevision=null, reason=null;
        boolean[] replayed={false};
        try {
            String auth = request.getHeader("Authorization");
            key = keys.authenticate(auth != null && auth.startsWith("Bearer ") ? auth.substring(7) : null);
            request.setAttribute(WebsiteAutomationController.KEY_ATTRIBUTE, key);
            keys.rateLimit(key);
            if (!"2.0".equals(rpc.get("jsonrpc"))) {auditStatus=400;return json(headers,id,-32600,"jsonrpc must be 2.0",400);}
            if (!"initialize".equals(method) && !"notifications/initialized".equals(method)) {
                String version = request.getHeader("MCP-Protocol-Version");
                if (version != null && !PROTOCOL.equals(version)) {auditStatus=400;return json(headers, id, -32600, "Unsupported MCP protocol version", 400);}
            }
            if (method.startsWith("notifications/")) return new ResponseEntity<Object>(headers, HttpStatus.ACCEPTED);
            if (id == null || !(id instanceof String || id instanceof Number)) {auditStatus=400;return json(headers, null, -32600, "Missing or invalid JSON-RPC id", 400);}
            Object result;
            switch (method) {
                case "initialize":
                    result = map("protocolVersion", PROTOCOL, "capabilities", map("tools", map("listChanged", false)), "serverInfo", map("name", "lyixi-website", "version", "1.1.0"), "instructions", "Inspect tools/list. Writes require idempotencyKey; updates require expectedRevision from a read. operations_get reconciles a timed-out write. Release activation can roll back to an earlier release. Use runId, sourceRevision and changeReason for audit correlation.");
                    break;
                case "ping": result = Collections.emptyMap(); break;
                case "tools/list": result = map("tools", tools(key, request)); break;
                case "tools/call":
                    Map<String, Object> params = object(rpc.get("params"));
                    String name = string(params.get("name"));
                    action = "tools/call/" + name;
                    if (name == null) {auditStatus=400;return json(headers, id, -32602, "Tool name is required", 400);}
                    Map<String,Object> args=new LinkedHashMap<String,Object>(object(params.get("arguments")));
                    idem=string(args.get("idempotencyKey"));runId=string(args.get("runId"));sourceRevision=string(args.get("sourceRevision"));reason=string(args.get("changeReason"));
                    String permission=permission(name);
                    if(permission==null)throw new BusinessException(ErrorCode.NOT_FOUND,"工具不存在");
                    if(!permission.isEmpty())keys.require(key,permission,string(args.get("slug")));
                    validateArguments(name,args,key,request);
                    idem=string(args.get("idempotencyKey"));
                    if(idem==null)idem=request.getHeader("Idempotency-Key");
                    runId=string(args.get("runId"));sourceRevision=string(args.get("sourceRevision"));reason=string(args.get("changeReason"));
                    request.setAttribute("mcpSourceRevision",sourceRevision);request.setAttribute("mcpChangeReason",reason);
                    final Key callingKey=key;
                    final Map<String,Object> clean=new LinkedHashMap<String,Object>(args);
                    if(WebsiteMcpGuardService.writes(name))for(String meta:Arrays.asList("idempotencyKey","expectedRevision","runId","sourceRevision","changeReason"))clean.remove(meta);
                    Object data=guard.execute(key.id,name,args,idem,()->{
                        try{return call(callingKey,request,name,clean);}catch(IOException ex){throw new java.io.UncheckedIOException(ex);}
                    },()->replayed[0]=true);
                    headers.set("Idempotency-Replayed",String.valueOf(replayed[0]));
                    result = map("content", Collections.singletonList(map("type", "text", "text", mapper.writeValueAsString(data))), "structuredContent", map("data", data,"requestId",requestId,"replayed",replayed[0]));
                    break;
                default: auditStatus=404;return json(headers, id, -32601, "Method not found", 404);
            }
            return new ResponseEntity<Object>(map("jsonrpc", "2.0", "id", id, "result", result), headers, HttpStatus.OK);
        } catch (BusinessException ex) {
            auditStatus = ex.errorCode().code();
            if (key == null) return json(headers, id, -32001, ex.getMessage(), 401);
            return new ResponseEntity<Object>(map("jsonrpc", "2.0", "id", id, "result", map("content", Collections.singletonList(map("type", "text", "text", ex.getMessage())), "structuredContent", map("code", ex.errorCode().code(), "message", ex.getMessage(),"requestId",requestId), "isError", true)), headers, HttpStatus.OK);
        } catch (IllegalArgumentException ex) {
            auditStatus = 400;
            return json(headers, id, -32602, "Invalid tool arguments", 400);
        } catch (Exception ex) {
            auditStatus = 500;
            return json(headers, id, -32603, "Internal error", 500);
        } finally {
            keys.audit(key == null ? null : key.id, requestId, "MCP", action, request.getRemoteAddr(), request.getHeader("User-Agent"), auditStatus, (System.nanoTime() - start) / 1_000_000L);
            keys.auditDetails(requestId,runId,sourceRevision,reason,idem,replayed[0]);
        }
    }

    private ResponseEntity<Object> json(HttpHeaders headers, Object id, int code, String message, int status) {
        return new ResponseEntity<Object>(map("jsonrpc", "2.0", "id", id, "error", map("code", code, "message", message)), headers, HttpStatus.valueOf(status));
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> tools(Key key, HttpServletRequest request) {
        Map<String, Object> spec = operations.openApi(request);
        Map<String, Object> paths = (Map<String, Object>) spec.get("paths");
        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        for (Map.Entry<String, Object> path : paths.entrySet()) {
            Map<String, Object> methods = (Map<String, Object>) path.getValue();
            for (Map.Entry<String, Object> method : methods.entrySet()) {
                Map<String, Object> operation = (Map<String, Object>) method.getValue();
                String name = toolName(path.getKey(), method.getKey());
                Map<String, Object> schema = map("type", "object", "properties", new LinkedHashMap<String, Object>());
                Map<String, Object> body = (Map<String, Object>) operation.get("requestBody");
                if (body != null) {
                    Map<String, Object> content = (Map<String, Object>) body.get("content");
                    Map<String, Object> contentType = (Map<String, Object>) content.values().iterator().next();
                    schema = new LinkedHashMap<String, Object>((Map<String, Object>) contentType.get("schema"));
                }
                Map<String, Object> properties = new LinkedHashMap<String, Object>((Map<String, Object>) schema.get("properties"));
                List<String> required = new ArrayList<String>((List<String>) schema.getOrDefault("required", Collections.emptyList()));
                if (path.getKey().contains("{slug}")) {
                    Map<String, Object> slugSchema = map("type", "string", "description", "Target resource slug");
                    if (name.startsWith("products_") && !key.productSlugs.isEmpty()) slugSchema.put("enum", new ArrayList<String>(key.productSlugs));
                    properties.put("slug", slugSchema);
                    if (!required.contains("slug")) required.add("slug");
                }
                if (path.getKey().contains("{id}")) {
                    properties.put("id", map("type", "integer", "description", "Media ID"));
                    required.add("id");
                }
                if ("media_upload".equals(name)) {
                    properties.clear(); required.clear();
                    properties.put("fileName", map("type", "string"));
                    properties.put("contentType", map("type", "string"));
                    properties.put("dataBase64", map("type", "string", "description", "Base64 encoded file bytes; maximum 20 MB"));
                    properties.put("productSlug",map("type","string","description","Optional associated product; required for product-scoped Keys"));
                    required.addAll(Arrays.asList("fileName", "contentType", "dataBase64"));
                    if (!key.productSlugs.isEmpty()) {
                        properties.put("productSlug", map("type", "string", "enum", new ArrayList<String>(key.productSlugs)));
                        required.add("productSlug");
                    }
                }
                if ("site_update".equals(name)) {
                    properties.putAll(WebsiteMcpExtraService.siteProperties());
                }
                schema.put("properties", properties);
                schema.put("required", required);
                schema.put("additionalProperties", false);
                result.add(map("name", name, "description", operation.get("summary"), "inputSchema", schema));
            }
        }
        if (key.permissions.contains("media.upload")) {
            Map<String, Object> startFields = map("fileName", map("type", "string"), "contentType", map("type", "string"), "sizeBytes", map("type", "integer", "minimum", 1));
            startFields.put("productSlug",map("type","string","description","Optional associated product; required for product-scoped Keys"));
            List<String> startRequired = new ArrayList<String>(Arrays.asList("fileName", "contentType", "sizeBytes"));
            if (!key.productSlugs.isEmpty()) { startFields.put("productSlug", map("type", "string", "enum", new ArrayList<String>(key.productSlugs))); startRequired.add("productSlug"); }
            result.add(tool("media_upload_start", "Start a chunked media upload for files larger than 20 MB", startFields, startRequired));
            result.add(tool("media_upload_chunk", "Append up to 8 MB of Base64 bytes at the exact offset; identical retries are safe", map("uploadId", map("type", "string"), "offset", map("type", "integer"), "dataBase64", map("type", "string")), Arrays.asList("uploadId", "offset", "dataBase64")));
            result.add(tool("media_upload_finish", "Validate and save the completed media upload", map("uploadId", map("type", "string")), Collections.singletonList("uploadId")));
            result.add(tool("media_upload_cancel", "Discard an unfinished upload", map("uploadId", map("type", "string")), Collections.singletonList("uploadId")));
            result.add(tool("media_upload_status", "Read current upload offset and expiry for resuming; upload sessions expire after an idle hour and do not survive a server restart", map("uploadId",map("type","string")),Collections.singletonList("uploadId")));
        }
        result.addAll(extra.tools(key));
        for(Map<String,Object> entry:result) {
            String name=(String)entry.get("name");
            Map<String,Object> schema=(Map<String,Object>)entry.get("inputSchema");
            Map<String,Object> fields=(Map<String,Object>)schema.get("properties");
            List<String> required=(List<String>)schema.get("required");
            if(name.endsWith("_list"))fields.putAll(WebsiteMcpExtraService.page());
            if(WebsiteMcpGuardService.writes(name)) {
                fields.put("idempotencyKey",map("type","string","minLength",1,"maxLength",128,"description","Required for safe retry; same Key and same arguments replay the stored successful result"));
                required.add("idempotencyKey");
                for(String meta:Arrays.asList("runId","sourceRevision","changeReason"))fields.put(meta,map("type","string","maxLength",meta.equals("changeReason")?500:128));
                if(name.endsWith("_update")||name.endsWith("_delete")||name.endsWith("_publish")||name.equals("releases_activate")||name.equals("releases_deactivate")) {
                    fields.put("expectedRevision",map("type","string","description","Required revision returned by a read; releases_activate uses the product revision"));required.add("expectedRevision");
                }
            }
            if(name.startsWith("releases_")&&!key.productSlugs.isEmpty())((Map<String,Object>)fields.get("slug")).put("enum",new ArrayList<String>(key.productSlugs));
            entry.put("annotations",map("readOnlyHint",!WebsiteMcpGuardService.writes(name),"destructiveHint",name.endsWith("_delete"),"idempotentHint",true,"openWorldHint",false));
        }
        return result;
    }

    private Map<String, Object> tool(String name, String description, Map<String, Object> properties, List<String> required) {
        return map("name", name, "description", description, "inputSchema", map("type", "object", "properties", properties, "required", new ArrayList<String>(required), "additionalProperties", false));
    }

    private String toolName(String path, String method) {
        String[] p = path.split("/");
        String resource = p[3];
        if ("site".equals(resource)) return "get".equals(method) ? "site_read" : "site_update";
        if ("media".equals(resource)) return p.length == 4 ? ("get".equals(method) ? "media_list" : "media_upload") : ("patch".equals(method) ? "media_update" : "media_delete");
        if (p.length == 4) return resource + ("get".equals(method) ? "_list" : "_create");
        if (p.length == 6) return resource + "_publish";
        return resource + ("get".equals(method) ? "_get" : "patch".equals(method) ? "_update" : "_delete");
    }

    private Object call(Key key, HttpServletRequest request, String name, Map<String, Object> args) throws IOException {
        String permission = permission(name);
        if (permission == null) throw new BusinessException(ErrorCode.NOT_FOUND, "工具不存在");
        String slug = string(args.get("slug"));
        if(!permission.isEmpty())keys.require(key, permission, slug);
        if(("products_create".equals(name)||"products_update".equals(name))&&args.containsKey("iconUrl"))extra.requireIconScope(key,string(args.get("iconUrl")));
        if(name.startsWith("media_")&&!name.startsWith("media_upload")&&args.containsKey("id"))extra.requireMediaScope(key,number(args.get("id")));
        if(WebsiteMcpExtraService.permission(name)!=null)return extra.call(key,request,name,args);
        switch (name) {
            case "products_list": return WebsiteMcpExtraService.slice(operations.products(request).getData(),args);
            case "products_get": return operations.product(required(slug, "slug")).getData();
            case "products_create": return operations.createProduct(request, validated(args, AdminWebsiteController.ProductRequest.class)).getData();
            case "products_update": return operations.updateProduct(request, required(slug, "slug"), without(args, "slug")).getData();
            case "products_delete": return operations.deleteProduct(required(slug, "slug")).getData();
            case "products_publish": return operations.productStatus(required(slug, "slug"), status(args)).getData();
            case "articles_list": return WebsiteMcpExtraService.slice(operations.articles().getData(),args);
            case "articles_get": return operations.article(required(slug, "slug")).getData();
            case "articles_create": return operations.createArticle(validated(args, AdminWebsiteController.ArticleRequest.class)).getData();
            case "articles_update": return operations.updateArticle(request, required(slug, "slug"), without(args, "slug")).getData();
            case "articles_delete": return operations.deleteArticle(required(slug, "slug")).getData();
            case "articles_publish": return operations.articleStatus(required(slug, "slug"), status(args)).getData();
            case "pages_list": return WebsiteMcpExtraService.slice(operations.pages().getData(),args);
            case "pages_get": return operations.page(required(slug, "slug")).getData();
            case "pages_create": return operations.createPage(validated(args, AdminWebsiteController.PageRequest.class)).getData();
            case "pages_update": return operations.updatePage(request, required(slug, "slug"), without(args, "slug")).getData();
            case "pages_delete": return operations.deletePage(required(slug, "slug")).getData();
            case "pages_publish": return operations.pageStatus(required(slug, "slug"), status(args)).getData();
            case "media_list": return WebsiteMcpExtraService.slice(operations.media().getData().stream().filter(item->key.productSlugs.isEmpty()||key.productSlugs.contains(item.getProductSlug())).collect(java.util.stream.Collectors.toList()),args);
            case "media_upload": return upload(request, key, args);
            case "media_upload_start": {
                String productSlug = string(args.get("productSlug"));
                if (!key.productSlugs.isEmpty()) keys.require(key, "media.upload", required(productSlug, "productSlug"));
                return uploads.start(key.id, required(string(args.get("fileName")), "fileName"), required(string(args.get("contentType")), "contentType"), productSlug, number(args.get("sizeBytes")));
            }
            case "media_upload_chunk": return uploads.append(key.id, required(string(args.get("uploadId")), "uploadId"), number(args.get("offset")), required(string(args.get("dataBase64")), "dataBase64"));
            case "media_upload_finish": {
                String uploadId = required(string(args.get("uploadId")), "uploadId");
                Object saved=operations.upload(request,uploads.finish(key.id,uploadId),uploads.productSlug(key.id,uploadId)).getData();
                org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization(){@Override public void afterCommit(){uploads.remove(key.id,uploadId);}});
                return saved;
            }
            case "media_upload_cancel": uploads.remove(key.id, required(string(args.get("uploadId")), "uploadId")); return map("cancelled", true);
            case "media_upload_status":return uploads.status(key.id,required(string(args.get("uploadId")),"uploadId"));
            case "media_update": return operations.updateMedia(number(args.get("id")), without(args, "id")).getData();
            case "media_delete": return operations.deleteMedia(number(args.get("id"))).getData();
            case "site_read": return operations.site().getData();
            case "site_update": return operations.updateSite(args).getData();
            default: throw new BusinessException(ErrorCode.NOT_FOUND, "工具不存在");
        }
    }

    private Object upload(HttpServletRequest request, Key key, Map<String, Object> args) {
        String fileName = required(string(args.get("fileName")), "fileName");
        String type = required(string(args.get("contentType")), "contentType");
        String base64 = required(string(args.get("dataBase64")), "dataBase64");
        if (base64.length() > 28_000_000) throw new BusinessException(ErrorCode.BAD_REQUEST, "文件不能超过 20 MB");
        byte[] bytes = Base64.getDecoder().decode(base64);
        if (bytes.length > 20_000_000) throw new BusinessException(ErrorCode.BAD_REQUEST, "文件不能超过 20 MB");
        String productSlug = string(args.get("productSlug"));
        if (!key.productSlugs.isEmpty() && productSlug == null) throw new BusinessException(ErrorCode.BAD_REQUEST, "需要 productSlug");
        if (productSlug != null) keys.require(key, "media.upload", productSlug);
        MultipartFile file = new MultipartFile() {
            public String getName() { return "file"; }
            public String getOriginalFilename() { return fileName; }
            public String getContentType() { return type; }
            public boolean isEmpty() { return bytes.length == 0; }
            public long getSize() { return bytes.length; }
            public byte[] getBytes() { return bytes; }
            public InputStream getInputStream() { return new ByteArrayInputStream(bytes); }
            public void transferTo(java.io.File dest) throws IOException { java.nio.file.Files.write(dest.toPath(), bytes); }
        };
        return operations.upload(request, file, productSlug).getData();
    }

    private String permission(String name) {
        String extension=WebsiteMcpExtraService.permission(name);if(extension!=null)return extension;
        if (name.startsWith("media_upload_")) return Arrays.asList("media_upload_start", "media_upload_chunk", "media_upload_finish", "media_upload_cancel","media_upload_status").contains(name) ? "media.upload" : null;
        String[] parts = name.split("_");
        if (parts.length != 2) return null;
        String resource = parts[0], action = parts[1];
        if ("media".equals(resource)) action = "list".equals(action) ? "read" : action;
        else if ("list".equals(action) || "get".equals(action)) action = "read";
        else if ("publish".equals(action)) action = "publish";
        if (!Arrays.asList("products", "articles", "pages", "media", "site").contains(resource)) return null;
        String permission = resource + "." + action;
        return WebsiteAutomationKeyService.PERMISSIONS.contains(permission) ? permission : null;
    }
    private WebsiteAutomationController.Status status(Map<String, Object> args) {
        WebsiteAutomationController.Status body = new WebsiteAutomationController.Status();
        body.status = ContentStatus.valueOf(required(string(args.get("status")), "status"));
        return body;
    }
    private <T> T validated(Map<String,Object> args,Class<T> type){T value=mapper.convertValue(args,type);if(!validator.validate(value).isEmpty())throw new IllegalArgumentException("Invalid required fields");return value;}
    @SuppressWarnings("unchecked") private void validateArguments(String name,Map<String,Object> args,Key key,HttpServletRequest request){
        Map<String,Object> schema=null;for(Map<String,Object> tool:tools(key,request))if(name.equals(tool.get("name")))schema=(Map<String,Object>)tool.get("inputSchema");
        if(schema==null)throw new BusinessException(ErrorCode.FORBIDDEN,"工具未授权");
        Map<String,Object> properties=(Map<String,Object>)schema.get("properties");
        for(String field:(List<String>)schema.get("required"))if(!args.containsKey(field)&&!(field.equals("idempotencyKey")&&request.getHeader("Idempotency-Key")!=null))throw new IllegalArgumentException("Missing "+field);
        for(Map.Entry<String,Object> arg:args.entrySet()){
            Map<String,Object> property=(Map<String,Object>)properties.get(arg.getKey());Object v=arg.getValue();
            if(property==null)throw new IllegalArgumentException("Unknown argument");
            String type=String.valueOf(property.get("type"));
            if("array".equals(type)&&!(v instanceof List))throw new IllegalArgumentException("Expected array");
            if("actions".equals(arg.getKey())){
                if(((List<?>)v).size()>20)throw new IllegalArgumentException("Too many buttons");
                for(Object entry:(List<?>)v){
                    if(!(entry instanceof Map))throw new IllegalArgumentException("Expected button object");
                    Map<?,?> button=(Map<?,?>)entry;
                    if(!button.containsKey("label")||!button.containsKey("url"))throw new IllegalArgumentException("Button label and url required");
                    for(Map.Entry<?,?> field:button.entrySet())if(!Arrays.asList("label","url","type","channel").contains(field.getKey())||!(field.getValue() instanceof String))throw new IllegalArgumentException("Invalid button field");
                }
            }
            if("string".equals(type)&&!(v instanceof String)||"integer".equals(type)&&(!(v instanceof Number)||!v.toString().matches("-?[0-9]+"))||"boolean".equals(type)&&!(v instanceof Boolean))throw new IllegalArgumentException("Invalid type");
            if(v instanceof Number){double n=((Number)v).doubleValue();if(property.containsKey("minimum")&&n<((Number)property.get("minimum")).doubleValue()||property.containsKey("maximum")&&n>((Number)property.get("maximum")).doubleValue())throw new IllegalArgumentException("Out of range");}
            if(v instanceof String&&property.containsKey("maxLength")&&((String)v).length()>((Number)property.get("maxLength")).intValue())throw new IllegalArgumentException("Text too long");
            if(property.containsKey("enum")&&!((Collection<?>)property.get("enum")).contains(v))throw new IllegalArgumentException("Invalid choice");
        }
    }
    private Long number(Object value) { if (!(value instanceof Number)||!value.toString().matches("[0-9]+")) throw new IllegalArgumentException("id"); return ((Number) value).longValue(); }
    private String required(String value, String field) { if (value == null || value.trim().isEmpty()) throw new IllegalArgumentException(field); return value; }
    private String string(Object value) { return value instanceof String ? (String) value : null; }
    @SuppressWarnings("unchecked") private Map<String, Object> object(Object value) { return value instanceof Map ? (Map<String, Object>) value : Collections.emptyMap(); }
    private Map<String, Object> without(Map<String, Object> args, String field) { Map<String, Object> copy = new LinkedHashMap<String, Object>(args); copy.remove(field); return copy; }
    private Map<String, Object> map(Object... pairs) { Map<String, Object> result = new LinkedHashMap<String, Object>(); for (int i = 0; i < pairs.length; i += 2) result.put((String) pairs[i], pairs[i + 1]); return result; }
}

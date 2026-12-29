package com.lianpayhub.web.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.website.*;
import com.lianpayhub.service.website.WebsiteAutomationKeyService;
import com.lianpayhub.service.website.WebsiteAutomationKeyService.Key;
import com.lianpayhub.service.website.WebsiteContentService;
import com.lianpayhub.service.website.WebsiteMediaService;
import com.lianpayhub.web.admin.AdminWebsiteController;
import java.util.*;
import java.util.stream.Collectors;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@org.springframework.stereotype.Component
public class WebsiteAutomationController {
    public static final String KEY_ATTRIBUTE = "websiteAutomationKey";
    private final WebsiteAutomationKeyService keys;
    private final WebsiteContentService content;
    private final WebsiteMediaService media;
    private final AdminWebsiteController admin;
    private final ObjectMapper mapper;
    private final jakarta.validation.Validator validator;

    public WebsiteAutomationController(WebsiteAutomationKeyService keys, WebsiteContentService content,
            WebsiteMediaService media, AdminWebsiteController admin, ObjectMapper mapper, jakarta.validation.Validator validator) {
        this.keys = keys; this.content = content; this.media = media; this.admin = admin; this.mapper = mapper; this.validator=validator;
    }

    @GetMapping("/openapi.json") public Map<String, Object> openApi(HttpServletRequest request) {
        Key key = key(request);
        Map<String, Object> spec = new LinkedHashMap<String, Object>();
        spec.put("openapi", "3.0.3");
        spec.put("info", map("title", "Website Automation API", "version", "1.0.0"));
        spec.put("x-key", map("name", key.name, "permissions", key.permissions, "productSlugs", key.productSlugs));
        spec.put("servers", Collections.singletonList(map("url", request.getRequestURL().toString().replace(request.getRequestURI(), ""))));
        spec.put("x-business-errors", Arrays.asList(map("code", 1401, "meaning", "API Key 无效、已过期或禁用"), map("code", 403, "meaning", "权限或产品范围不足"), map("code", 404, "meaning", "资源不存在"), map("code", 409, "meaning", "slug 冲突")));
        spec.put("components", map("securitySchemes", map("ApiKey", map("type", "apiKey", "in", "header", "name", "X-API-Key"))));
        Map<String, Object> paths = new LinkedHashMap<String, Object>();
        for (String resource : Arrays.asList("products", "articles", "pages")) {
            add(paths, key, resource + ".read", "/automation/website/" + resource, "get", "List " + resource, null);
            add(paths, key, resource + ".read", "/automation/website/" + resource + "/{slug}", "get", "Get " + resource + " by slug", null);
            add(paths, key, resource + ".create", "/automation/website/" + resource, "post", "Create draft", schema(resource, true));
            add(paths, key, resource + ".update", "/automation/website/" + resource + "/{slug}", "patch", "Update fields; omitted fields stay unchanged. Published content also requires " + resource + ".publish", schema(resource, false));
            add(paths, key, resource + ".delete", "/automation/website/" + resource + "/{slug}", "delete", "Delete draft", null);
            add(paths, key, resource + ".publish", "/automation/website/" + resource + "/{slug}/status", "patch", "Publish or withdraw", map("type", "object", "required", Collections.singletonList("status"), "properties", map("status", map("type", "string", "enum", Arrays.asList("PUBLISHED", "DRAFT")))));
        }
        add(paths, key, "media.read", "/automation/website/media", "get", "List uploaded media", null);
        add(paths, key, "media.upload", "/automation/website/media", "post", "Upload image (including GIF), MP4/WebM video, or supported application package to the media library. Link the returned URL in product/article/page fields or rich-text HTML.", map("type", "object", "required", Collections.singletonList("file"), "properties", map("file", map("type", "string", "format", "binary"))));
        add(paths, key, "media.update", "/automation/website/media/{id}", "patch", "Update media title and description", map("type", "object", "properties", map("title", map("type", "string"), "altText", map("type", "string"), "description", map("type", "string"))));
        add(paths, key, "media.delete", "/automation/website/media/{id}", "delete", "Delete uploaded media", null);
        add(paths, key, "site.read", "/automation/website/site", "get", "Read site settings", null);
        add(paths, key, "site.update", "/automation/website/site", "patch", "Update site fields", map("type", "object", "properties", map("markdownTheme", map("type", "string", "enum", Arrays.asList("classic", "compact", "editorial"), "description", "Default theme for content converted from Markdown")), "additionalProperties", true));
        spec.put("paths", paths);
        return spec;
    }

    @GetMapping("/products") public ApiResponse<List<Map<String, Object>>> products(HttpServletRequest request) {
        Key key = key(request);
        return ApiResponse.ok(content.adminProducts().stream().filter(p -> key.productSlugs.isEmpty() || key.productSlugs.contains(p.getSlug()))
                .map(this::productView).collect(Collectors.toList()));
    }
    @GetMapping("/products/{slug}") public ApiResponse<Map<String, Object>> product(@PathVariable String slug) { return ApiResponse.ok(productView(findProduct(slug))); }
    @PostMapping("/products") public ApiResponse<Map<String, Object>> createProduct(HttpServletRequest request, @RequestBody AdminWebsiteController.ProductRequest body) {
        if (body == null || !validSlug(body.slug) || blank(body.name)) throw badRequest("slug 和 name 必填，且 slug 必须为小写字母、数字和连字符");
        keys.require(key(request), "products.create", body.slug);
        body.appId = null;
        body.publish = false;
        return ApiResponse.ok(productView(admin.createProduct(body).getData()));
    }
    @PatchMapping("/products/{slug}") public ApiResponse<Map<String, Object>> updateProduct(HttpServletRequest request, @PathVariable String slug, @RequestBody Map<String, Object> patch) {
        WebsiteProduct current = findProduct(slug);
        if (current.getStatus() == ContentStatus.PUBLISHED) keys.require(key(request), "products.publish", slug);
        if (patch.containsKey("contentFormat") && !patch.containsKey("content")) throw badRequest("修改 contentFormat 时必须同时提交 content");
        AdminWebsiteController.ProductRequest body = merged(current, patch, AdminWebsiteController.ProductRequest.class, productFields());
        body.publish = false;
        return ApiResponse.ok(productView(admin.updateProduct(current.getId(), body).getData()));
    }
    @DeleteMapping("/products/{slug}") public ApiResponse<Void> deleteProduct(@PathVariable String slug) {
        WebsiteProduct current = findProduct(slug);
        if (current.getStatus() == ContentStatus.PUBLISHED) throw badRequest("先撤回产品再删除");
        return admin.deleteProduct(current.getId());
    }
    @PatchMapping("/products/{slug}/status") public ApiResponse<WebsiteProduct> productStatus(@PathVariable String slug, @RequestBody Status body) {
        return admin.productStatus(findProduct(slug).getId(), status(body));
    }

    @GetMapping("/articles") public ApiResponse<List<WebsiteArticle>> articles() { return ApiResponse.ok(content.adminArticles()); }
    @GetMapping("/articles/{slug}") public ApiResponse<WebsiteArticle> article(@PathVariable String slug) { return ApiResponse.ok(findArticle(slug)); }
    @PostMapping("/articles") public ApiResponse<WebsiteArticle> createArticle(@RequestBody AdminWebsiteController.ArticleRequest body) {
        if (body == null || !validSlug(body.slug) || blank(body.title) || blank(body.category)) throw badRequest("slug、title 和 category 必填，且 slug 必须为小写字母、数字和连字符");
        body.publish = false;
        return admin.createArticle(body);
    }
    @PatchMapping("/articles/{slug}") public ApiResponse<WebsiteArticle> updateArticle(HttpServletRequest request, @PathVariable String slug, @RequestBody Map<String, Object> patch) {
        WebsiteArticle current = findArticle(slug);
        if (current.getStatus() == ContentStatus.PUBLISHED) keys.require(key(request), "articles.publish", null);
        if (patch.containsKey("contentFormat") && !patch.containsKey("content")) throw badRequest("修改 contentFormat 时必须同时提交 content");
        return admin.updateArticle(current.getId(), merged(current, patch, AdminWebsiteController.ArticleRequest.class,
                fields("category", "title", "excerpt", "coverUrl", "content", "contentFormat", "seoTitle", "seoDescription")));
    }
    @DeleteMapping("/articles/{slug}") public ApiResponse<Void> deleteArticle(@PathVariable String slug) {
        WebsiteArticle current = findArticle(slug);
        if (current.getStatus() == ContentStatus.PUBLISHED) throw badRequest("先撤回文章再删除");
        return admin.deleteArticle(current.getId());
    }
    @PatchMapping("/articles/{slug}/status") public ApiResponse<WebsiteArticle> articleStatus(@PathVariable String slug, @RequestBody Status body) {
        return admin.articleStatus(findArticle(slug).getId(), status(body));
    }

    @GetMapping("/pages") public ApiResponse<List<WebsitePage>> pages() { return ApiResponse.ok(content.adminPages()); }
    @GetMapping("/pages/{slug}") public ApiResponse<WebsitePage> page(@PathVariable String slug) { return ApiResponse.ok(findPage(slug)); }
    @PostMapping("/pages") public ApiResponse<WebsitePage> createPage(@RequestBody AdminWebsiteController.PageRequest body) {
        if (body == null || !validSlug(body.slug) || blank(body.title)) throw badRequest("slug 和 title 必填，且 slug 必须为小写字母、数字和连字符");
        body.publish = false;
        return admin.createPage(body);
    }
    @PatchMapping("/pages/{slug}") public ApiResponse<WebsitePage> updatePage(HttpServletRequest request, @PathVariable String slug, @RequestBody Map<String, Object> patch) {
        WebsitePage current = findPage(slug);
        if (current.getStatus() == ContentStatus.PUBLISHED) keys.require(key(request), "pages.publish", null);
        if (patch.containsKey("contentFormat") && !patch.containsKey("content")) throw badRequest("修改 contentFormat 时必须同时提交 content");
        return admin.updatePage(current.getId(), merged(current, patch, AdminWebsiteController.PageRequest.class,
                fields("title", "excerpt", "coverUrl", "content", "contentFormat", "seoTitle", "seoDescription", "sortOrder")));
    }
    @DeleteMapping("/pages/{slug}") public ApiResponse<Void> deletePage(@PathVariable String slug) {
        WebsitePage current = findPage(slug);
        if (current.getStatus() == ContentStatus.PUBLISHED) throw badRequest("先撤回页面再删除");
        return admin.deletePage(current.getId());
    }
    @PatchMapping("/pages/{slug}/status") public ApiResponse<WebsitePage> pageStatus(@PathVariable String slug, @RequestBody Status body) {
        return admin.pageStatus(findPage(slug).getId(), status(body));
    }

    @GetMapping("/media") public ApiResponse<List<WebsiteMedia>> media() { return ApiResponse.ok(media.list()); }
    @PostMapping(value = "/media", consumes = "multipart/form-data") public ApiResponse<WebsiteMedia> upload(HttpServletRequest request,
            @RequestPart("file") MultipartFile file, @RequestParam(required = false) String productSlug) {
        Key key = key(request);
        if (!key.productSlugs.isEmpty() && productSlug == null) throw new BusinessException(ErrorCode.BAD_REQUEST, "限定产品的 Key 上传资源时必须指定 productSlug");
        if (productSlug != null) keys.require(key, "media.upload", productSlug);
        WebsiteMedia asset=media.upload(file, file.getOriginalFilename(), null, null);
        asset.setProductSlug(productSlug);
        return ApiResponse.ok(asset);
    }
    @PatchMapping("/media/{id}") public ApiResponse<WebsiteMedia> updateMedia(@PathVariable Long id, @RequestBody Map<String, Object> patch) {
        WebsiteMedia current = media.list().stream().filter(item -> item.getId().equals(id)).findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "媒体不存在"));
        for (String field : patch.keySet()) if (!fields("title", "altText", "description").contains(field)) throw badRequest("不支持修改字段：" + field);
        return ApiResponse.ok(media.update(id, patch.containsKey("title") ? (String) patch.get("title") : current.getTitle(),
                patch.containsKey("altText") ? (String) patch.get("altText") : current.getAltText(),
                patch.containsKey("description") ? (String) patch.get("description") : current.getDescription()));
    }
    @DeleteMapping("/media/{id}") public ApiResponse<Void> deleteMedia(@PathVariable Long id) { media.delete(id); return ApiResponse.ok(null); }
    @GetMapping("/site") public ApiResponse<WebsiteSiteSettings> site() { return ApiResponse.ok(content.siteSettings()); }
    @PatchMapping("/site") public ApiResponse<WebsiteSiteSettings> updateSite(@RequestBody Map<String, Object> patch) {
        return ApiResponse.ok(content.patchAutomationSite(patch));
    }

    private Key key(HttpServletRequest request) { return (Key) request.getAttribute(KEY_ATTRIBUTE); }
    private Map<String, Object> productView(WebsiteProduct item) {
        Map<String, Object> value = new LinkedHashMap<String, Object>();
        value.put("id", item.getId()); value.put("slug", item.getSlug()); value.put("name", item.getName());
        value.put("tagline", item.getTagline()); value.put("summary", item.getSummary()); value.put("accentColor", item.getAccentColor());
        value.put("iconUrl", item.getIconUrl()); value.put("actions", item.getActions());
        value.put("coverUrl", item.getCoverUrl()); value.put("downloadUrl", item.getDownloadUrl()); value.put("downloadJson", item.getDownloadJson());
        value.put("purchaseUrl", item.getPurchaseUrl()); value.put("content", item.getContent()); value.put("contentSource", item.getContentSource()); value.put("contentFormat", item.getContentFormat()); value.put("mediaJson", item.getMediaJson());
        value.put("sortOrder", item.getSortOrder()); value.put("status", item.getStatus()); value.put("previewProject", item.getPreviewProject());
        value.put("previewVolume", item.getPreviewVolume()); value.put("previewChapter", item.getPreviewChapter()); value.put("previewExcerpt", item.getPreviewExcerpt());
        value.put("previewInsight", item.getPreviewInsight()); value.put("previewChapterTwo", item.getPreviewChapterTwo()); value.put("previewExcerptTwo", item.getPreviewExcerptTwo());
        value.put("previewChapterThree", item.getPreviewChapterThree()); value.put("previewExcerptThree", item.getPreviewExcerptThree());
        value.put("previewBody", item.getPreviewBody()); value.put("previewDraft", item.getPreviewDraft());
        value.put("createdAt", item.getCreatedAt()); value.put("updatedAt", item.getUpdatedAt());
        return value;
    }
    private WebsiteProduct findProduct(String slug) { return content.adminProducts().stream().filter(p -> p.getSlug().equals(slug)).findFirst().orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "产品不存在")); }
    private WebsiteArticle findArticle(String slug) { return content.adminArticles().stream().filter(p -> p.getSlug().equals(slug)).findFirst().orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "文章不存在")); }
    private WebsitePage findPage(String slug) { return content.adminPages().stream().filter(p -> p.getSlug().equals(slug)).findFirst().orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "页面不存在")); }
    private AdminWebsiteController.StatusRequest status(Status body) {
        if (body == null || body.status == null || body.status == ContentStatus.ARCHIVED) throw badRequest("状态只支持 DRAFT 或 PUBLISHED");
        AdminWebsiteController.StatusRequest request = new AdminWebsiteController.StatusRequest(); request.status = body.status; return request;
    }
    public static class Status { public ContentStatus status; }
    private BusinessException badRequest(String message) { return new BusinessException(ErrorCode.BAD_REQUEST, message); }
    private Set<String> productFields() { return fields("name", "tagline", "summary", "accentColor", "coverUrl", "iconUrl", "actions", "downloadUrl", "downloadJson", "purchaseUrl", "content", "contentFormat", "mediaJson", "sortOrder", "previewProject", "previewVolume", "previewChapter", "previewExcerpt", "previewInsight", "previewChapterTwo", "previewExcerptTwo", "previewChapterThree", "previewExcerptThree", "previewBody", "previewDraft"); }
    private Set<String> fields(String... names) { return new HashSet<String>(Arrays.asList(names)); }
    private <T> T merged(Object current, Map<String, Object> patch, Class<T> type, Set<String> allowed) {
        Map<String, Object> values = mapper.convertValue(current, Map.class);
        Set<String> retained = new HashSet<String>(allowed);
        retained.add("slug");
        if (current instanceof WebsiteProduct) retained.add("appId");
        values.keySet().retainAll(retained);
        if (current instanceof WebsiteProduct) {
            WebsiteProduct item = (WebsiteProduct) current;
            values.put("content", item.getContentSource() == null ? item.getContent() : item.getContentSource());
            values.put("contentFormat", item.getContentFormat());
        } else if (current instanceof WebsiteArticle) {
            WebsiteArticle item = (WebsiteArticle) current;
            values.put("content", item.getContentSource() == null ? item.getContent() : item.getContentSource());
            values.put("contentFormat", item.getContentFormat());
        } else if (current instanceof WebsitePage) {
            WebsitePage item = (WebsitePage) current;
            values.put("content", item.getContentSource() == null ? item.getContent() : item.getContentSource());
            values.put("contentFormat", item.getContentFormat());
        }
        for (Map.Entry<String, Object> entry : patch.entrySet()) {
            if (!allowed.contains(entry.getKey())) throw badRequest("不支持修改字段：" + entry.getKey());
            values.put(entry.getKey(), entry.getValue());
        }
        T result=mapper.convertValue(values,type);
        if(!validator.validate(result).isEmpty())throw badRequest("必填字段不能为空或格式无效");
        return result;
    }
    private Map<String, Object> schema(String resource, boolean create) {
        Map<String, Object> properties = new LinkedHashMap<String, Object>();
        String[] names = "products".equals(resource) ? new String[]{"slug", "name", "tagline", "summary", "accentColor", "coverUrl", "iconUrl", "actions", "downloadUrl", "downloadJson", "purchaseUrl", "content", "contentFormat", "mediaJson", "sortOrder", "previewProject", "previewVolume", "previewChapter", "previewExcerpt", "previewInsight", "previewChapterTwo", "previewExcerptTwo", "previewChapterThree", "previewExcerptThree", "previewBody", "previewDraft"}
                : "articles".equals(resource) ? new String[]{"slug", "category", "title", "excerpt", "coverUrl", "content", "contentFormat", "seoTitle", "seoDescription"}
                : new String[]{"slug", "title", "excerpt", "coverUrl", "content", "contentFormat", "seoTitle", "seoDescription", "sortOrder"};
        for (String name : names) {
            Map<String, Object> property = map("type", "sortOrder".equals(name) ? "integer" : "string", "description", fieldDescription(name));
            if ("contentFormat".equals(name)) property.put("enum", Arrays.asList("HTML", "MARKDOWN", "TXT"));
            properties.put(name, "actions".equals(name) ? actionsSchema() : property);
        }
        List<String> required = new ArrayList<String>();
        if (create) {
            required.add("slug");
            if ("products".equals(resource)) { required.add("name"); }
            else if ("articles".equals(resource)) { required.add("category"); required.add("title"); }
            else required.add("title");
        }
        return map("type", "object", "properties", properties, "required", required, "additionalProperties", false);
    }
    private Map<String,Object> actionsSchema() {
        return map("type","array","maxItems",20,"description",fieldDescription("actions"),"items",map("type","object","additionalProperties",false,"required",Arrays.asList("label","url"),"properties",map(
            "actionId",map("type","string","description","编辑已有按钮时保留原标识，新按钮省略"),
            "label",map("type","string","minLength",1,"maxLength",80),"url",map("type","string","maxLength",2048,"description","HTTP(S) or site-relative URL; empty hides this button"),
            "type",map("type","string","enum",Arrays.asList("DOWNLOAD","LINK"),"default","LINK","description","Optional compatibility metadata; omit for ordinary links. Does not change navigation behavior"),"channel",map("type","string","pattern","[a-z0-9_-]{1,64}","description","Optional release channel; preserve when editing"))));
    }
    private boolean validSlug(String slug) { return slug != null && slug.length() <= 80 && slug.matches("[a-z0-9]+(?:-[a-z0-9]+)*"); }
    private boolean blank(String value) { return value == null || value.trim().isEmpty(); }
    private String fieldDescription(String name) {
        if ("actions".equals(name)) return "有序产品按钮数组：仅需 label（标题）和 url（链接）；顺序即前台顺序，空链接隐藏，全部新窗口打开。省略保留原按钮，传 [] 清空。已有 channel 发布渠道元数据应保留，type 是可省略的兼容字段。";
        if ("iconUrl".equals(name)) return "可选产品图标：先上传图片到媒体库，将返回的 url 写入此字段；传空字符串移除，局部修改时省略则保留。与封面和画廊独立。";
        if ("content".equals(name)) return "正文内容；默认按 HTML 解析，也可通过 contentFormat 指定其他格式。图片需先上传媒体并将返回的相对 URL 写入正文。";
        if ("contentFormat".equals(name)) return "正文格式：HTML（默认）、MARKDOWN 或 TXT。原文与格式会保留，content 返回供展示的 HTML；Markdown 正文随站点主题变化。";
        if ("downloadUrl".equals(name)) return "旧版兼容字段；前台按钮请使用 actions。安装包版本由 releases 工具管理。";
        if ("downloadJson".equals(name)) return "安装包元数据的旧版兼容字段；前台入口使用 actions 数组，版本发布使用 releases 工具。";
        if ("mediaJson".equals(name)) return "展示媒体的 JSON 字符串数组，元素可含 id,url,title,altText,sortOrder。";
        if ("slug".equals(name)) return "唯一页面标识，只允许小写字母、数字和连字符，最长 80 字符。";
        if ("sortOrder".equals(name)) return "官网列表中的排序值，越小越靠前。";
        return "";
    }
    private void add(Map<String, Object> paths, Key key, String permission, String path, String method, String summary, Map<String, Object> schema) {
        if (!key.permissions.contains(permission)) return;
        String resource = path.split("/")[3];
        Map<String, Object> dataSchema = responseSchema(resource);
        if ("get".equals(method) && !path.contains("{")) dataSchema = map("type", "array", "items", dataSchema);
        Map<String, Object> apiResponseSchema = map("type", "object", "required", Arrays.asList("code", "message", "data"),
                "properties", map("code", map("type", "integer"), "message", map("type", "string"), "data", dataSchema));
        Map<String, Object> operation = map("summary", summary, "operationId", permission.replace('.', '_') + "_" + method + "_" + (path.contains("{slug}") ? "item" : "list"), "x-permission", permission,
                "security", Collections.singletonList(map("ApiKey", Collections.emptyList())), "responses", map("200", map("description", "Success; code=0 in ApiResponse", "content", map("application/json", map("schema", apiResponseSchema)))));
        if (path.contains("{slug}") || path.contains("{id}")) operation.put("parameters", Collections.singletonList(map("name", path.contains("{id}") ? "id" : "slug", "in", "path", "required", true, "schema", map("type", path.contains("{id}") ? "integer" : "string"))));
        if ("media.upload".equals(permission) && !key.productSlugs.isEmpty()) operation.put("parameters", Collections.singletonList(map("name", "productSlug", "in", "query", "required", true, "schema", map("type", "string", "enum", new ArrayList<String>(key.productSlugs)))));
        if (schema != null) operation.put("requestBody", map("required", true, "content", map("media.upload".equals(permission) ? "multipart/form-data" : "application/json", map("schema", schema))));
        ((Map<String, Object>) paths.computeIfAbsent(path, ignored -> new LinkedHashMap<String, Object>())).put(method, operation);
    }
    private Map<String, Object> responseSchema(String resource) {
        if ("products".equals(resource)) return map("type", "object", "properties", map("id", map("type", "integer"), "slug", map("type", "string"), "name", map("type", "string"), "tagline", map("type", "string"), "summary", map("type", "string"), "coverUrl", map("type", "string"), "iconUrl", map("type", "string", "description", "Optional product icon from uploaded image media"), "actions", actionsSchema(), "downloadUrl", map("type", "string"), "downloadJson", map("type", "string"), "mediaJson", map("type", "string"), "content", map("type", "string", "description", "Rendered HTML"), "contentSource", map("type", "string", "description", "Original submitted content"), "contentFormat", map("type", "string", "enum", Arrays.asList("HTML", "MARKDOWN", "TXT")), "status", map("type", "string", "enum", Arrays.asList("DRAFT", "PUBLISHED"))));
        if ("articles".equals(resource)) return map("type", "object", "properties", map("id", map("type", "integer"), "slug", map("type", "string"), "category", map("type", "string"), "title", map("type", "string"), "excerpt", map("type", "string"), "coverUrl", map("type", "string"), "content", map("type", "string", "description", "Rendered HTML"), "contentSource", map("type", "string", "description", "Original submitted content"), "contentFormat", map("type", "string", "enum", Arrays.asList("HTML", "MARKDOWN", "TXT")), "seoTitle", map("type", "string"), "seoDescription", map("type", "string"), "status", map("type", "string")));
        if ("pages".equals(resource)) return map("type", "object", "properties", map("id", map("type", "integer"), "slug", map("type", "string"), "title", map("type", "string"), "excerpt", map("type", "string"), "coverUrl", map("type", "string"), "content", map("type", "string", "description", "Rendered HTML"), "contentSource", map("type", "string", "description", "Original submitted content"), "contentFormat", map("type", "string", "enum", Arrays.asList("HTML", "MARKDOWN", "TXT")), "seoTitle", map("type", "string"), "seoDescription", map("type", "string"), "status", map("type", "string")));
        if ("media".equals(resource)) return map("type", "object", "properties", map("id", map("type", "integer"), "url", map("type", "string"), "fileName", map("type", "string"), "contentType", map("type", "string"), "sizeBytes", map("type", "integer"), "title", map("type", "string"), "altText", map("type", "string"), "description", map("type", "string")));
        return map("type", "object", "description", "Website site settings");
    }
    private Map<String, Object> map(Object... pairs) {
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2) result.put((String) pairs[i], pairs[i + 1]);
        return result;
    }
}

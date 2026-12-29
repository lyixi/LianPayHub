package com.lianpayhub.web.admin;

import com.lianpayhub.security.AdminAccess;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.domain.website.*;
import com.lianpayhub.service.website.WebsiteContentService;
import com.lianpayhub.service.website.WebsiteMediaService;
import com.lianpayhub.service.website.WebsiteCounterService;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.util.*;
import com.lianpayhub.security.AdminPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@org.springframework.transaction.annotation.Transactional
@RestController @RequestMapping("/admin/api/website")
public class AdminWebsiteController {
 private final ObjectMapper mapper;
 private final WebsiteCounterService counters;
 public record Counted<T>(@JsonUnwrapped T content, long viewCount, Map<String,Long> actionCounts) {}
 private final WebsiteContentService service; private final WebsiteMediaService media; private final com.lianpayhub.service.website.WebsiteContentFormatService formats;
 public AdminWebsiteController(WebsiteContentService service,WebsiteMediaService media,com.lianpayhub.service.website.WebsiteContentFormatService formats, ObjectMapper mapper, WebsiteCounterService counters){this.counters=counters;this.mapper=mapper;this.service=service;this.media=media;this.formats=formats;}
 @AdminAccess("products.read")
 @GetMapping("/products") public ApiResponse<List<Counted<WebsiteProduct>>> products(){
     Map<String,Long> views=counters.totals("PRODUCT");
     Map<String,Long> clicks=counters.totals("ACTION");
     return ApiResponse.ok(service.adminProducts().stream().map(item -> {
         Map<String,Long> actions=new HashMap<>();
         for(ProductAction action:item.getActions())
             actions.put(action.actionId,clicks.getOrDefault(item.getId()+":"+action.actionId,0L));
         return new Counted<>(item,views.getOrDefault(item.getId().toString(),0L),actions);
     }).toList());
 }
 @AdminAccess("products.create")
 @PostMapping("/products") public ApiResponse<WebsiteProduct> createProduct(@Valid @RequestBody ProductRequest r){return ApiResponse.ok(publish(store(service.createProduct(r.slug,r.appId,r.name,r.tagline,r.summary,r.accentColor,r.coverUrl,r.downloadUrl,r.downloadJson,r.purchaseUrl,formats.render(r.content,r.contentFormat),r.mediaJson,r.sortOrder,r.previewProject,r.previewVolume,r.previewChapter,r.previewExcerpt,r.previewInsight,r.previewChapterTwo,r.previewExcerptTwo,r.previewChapterThree,r.previewExcerptThree,r.previewBody,r.previewDraft),r.content,r.contentFormat,r.iconUrl,r.actions),r.publish));}
 public record ProductOrder(@NotEmpty List<@NotNull @Positive Long> ids) {}
 @AdminAccess("products.update")
 @PatchMapping("/products/order")
 public ApiResponse<Void> orderProducts(@Valid @RequestBody ProductOrder order) {
     service.orderProducts(order.ids());
     return ApiResponse.ok(null);
 }
 @AdminAccess("products.update")
 @PutMapping("/products/{id}") public ApiResponse<WebsiteProduct> updateProduct(@PathVariable Long id,@Valid @RequestBody ProductRequest r){
     if ("MARKDOWN".equals(formats.normalizeFormat(r.contentFormat)) && WebsiteProduct.isRenderedMarkdown(r.content)) {
         throw new BusinessException(ErrorCode.BAD_REQUEST,
                 "请刷新后台后重试，Markdown 正文不能直接使用渲染后的 HTML");
     }
     return ApiResponse.ok(publish(store(service.updateProduct(id,r.appId,r.name,r.tagline,r.summary,r.accentColor,r.coverUrl,r.downloadUrl,r.downloadJson,r.purchaseUrl,formats.render(r.content,r.contentFormat),r.mediaJson,r.sortOrder,r.previewProject,r.previewVolume,r.previewChapter,r.previewExcerpt,r.previewInsight,r.previewChapterTwo,r.previewExcerptTwo,r.previewChapterThree,r.previewExcerptThree,r.previewBody,r.previewDraft),r.content,r.contentFormat,r.iconUrl,r.actions),r.publish));}
 @AdminAccess("products.update")
 @PatchMapping("/products/{id}/status") public ApiResponse<WebsiteProduct> productStatus(@PathVariable Long id,@RequestBody StatusRequest r){return ApiResponse.ok(service.productStatus(id,r.status));}
 @AdminAccess("products.delete")
 @DeleteMapping("/products/{id}") public ApiResponse<Void> deleteProduct(@PathVariable Long id){service.deleteProduct(id);return ApiResponse.ok(null);}
 @AdminAccess("articles.read")
 @GetMapping("/articles") public ApiResponse<List<Counted<WebsiteArticle>>> articles(){
     Map<String,Long> views=counters.totals("ARTICLE");
     return ApiResponse.ok(service.adminArticles().stream().map(item -> {
         return new Counted<>(item,views.getOrDefault(item.getId().toString(),0L),null);
     }).toList());
 }
 @AdminAccess("articles.create")
 @PostMapping("/articles") public ApiResponse<WebsiteArticle> createArticle(@Valid @RequestBody ArticleRequest r){return ApiResponse.ok(publish(store(service.createArticle(r.slug,r.category,r.title,r.excerpt,r.coverUrl,formats.render(r.content,r.contentFormat),r.seoTitle,r.seoDescription),r.content,r.contentFormat),r.publish));}
 @AdminAccess("articles.update")
 @PutMapping("/articles/{id}") public ApiResponse<WebsiteArticle> updateArticle(@PathVariable Long id,@Valid @RequestBody ArticleRequest r){return ApiResponse.ok(publish(store(service.updateArticle(id,r.category,r.title,r.excerpt,r.coverUrl,formats.render(r.content,r.contentFormat),r.seoTitle,r.seoDescription),r.content,r.contentFormat),r.publish));}
 @AdminAccess("articles.update")
 @PatchMapping("/articles/{id}/status") public ApiResponse<WebsiteArticle> articleStatus(@PathVariable Long id,@RequestBody StatusRequest r){return ApiResponse.ok(service.articleStatus(id,r.status));}
 @AdminAccess("articles.delete")
 @DeleteMapping("/articles/{id}") public ApiResponse<Void> deleteArticle(@PathVariable Long id){service.deleteArticle(id);return ApiResponse.ok(null);}
 @AdminAccess("pages.read")
 @GetMapping("/pages") public ApiResponse<List<Counted<WebsitePage>>> pages(){
     Map<String,Long> views=counters.totals("PAGE");
     return ApiResponse.ok(service.adminPages().stream().map(item -> {
         return new Counted<>(item,views.getOrDefault(item.getId().toString(),0L),null);
     }).toList());
 }
 @AdminAccess("pages.create")
 @PostMapping("/pages") public ApiResponse<WebsitePage> createPage(@Valid @RequestBody PageRequest r){return ApiResponse.ok(publish(store(service.createPage(r.slug,r.title,r.excerpt,r.coverUrl,formats.render(r.content,r.contentFormat),r.seoTitle,r.seoDescription,r.sortOrder),r.content,r.contentFormat),r.publish));}
 @AdminAccess("pages.update")
 @PutMapping("/pages/{id}") public ApiResponse<WebsitePage> updatePage(@PathVariable Long id,@Valid @RequestBody PageRequest r){return ApiResponse.ok(publish(store(service.updatePage(id,r.title,r.excerpt,r.coverUrl,formats.render(r.content,r.contentFormat),r.seoTitle,r.seoDescription,r.sortOrder),r.content,r.contentFormat),r.publish));}
 @AdminAccess("pages.update")
 @PatchMapping("/pages/{id}/status") public ApiResponse<WebsitePage> pageStatus(@PathVariable Long id,@RequestBody StatusRequest r){return ApiResponse.ok(service.pageStatus(id,r.status));}
 @AdminAccess("pages.delete")
 @DeleteMapping("/pages/{id}") public ApiResponse<Void> deletePage(@PathVariable Long id){service.deletePage(id);return ApiResponse.ok(null);}
 @AdminAccess("media.read")
 @GetMapping("/media") public ApiResponse<List<WebsiteMedia>> media(){return ApiResponse.ok(media.list());}
 @AdminAccess("media.read")
 @GetMapping("/media/formats") public ApiResponse<Map<String,Object>> mediaFormats(){return ApiResponse.ok(WebsiteMediaService.formats());}
 @AdminAccess("media.create")
 @PostMapping(value="/media",consumes="multipart/form-data") public ApiResponse<WebsiteMedia> uploadMedia(@RequestPart("file") MultipartFile file,@RequestParam(required=false) String title,@RequestParam(required=false) String altText,@RequestParam(required=false) String description){return ApiResponse.ok(media.upload(file,title,altText,description));}
 @AdminAccess("media.update")
 @PutMapping("/media/{id}") public ApiResponse<WebsiteMedia> updateMedia(@PathVariable Long id,@RequestBody MediaRequest r){return ApiResponse.ok(media.update(id,r.title,r.altText,r.description));}
 @AdminAccess("media.delete")
 @DeleteMapping("/media/{id}") public ApiResponse<Void> deleteMedia(@PathVariable Long id){media.delete(id);return ApiResponse.ok(null);}
 @AdminAccess("leads.read")
 @GetMapping("/leads") public ApiResponse<List<WebsiteLead>> leads(){return ApiResponse.ok(service.adminLeads());}
 @AdminAccess("leads.update")
 @PatchMapping("/leads/{id}/status") public ApiResponse<WebsiteLead> leadStatus(@PathVariable Long id,@RequestBody LeadStatusRequest r){return ApiResponse.ok(service.leadStatus(id,r.status));}
 @AdminAccess("content.read")
 @GetMapping("/content")
 public ApiResponse<Map<String,Object>> homeContent() { return ApiResponse.ok(service.siteSettings().homeContent()); }

 @AdminAccess("content.update")
 @PutMapping("/content")
 public ApiResponse<Map<String,Object>> updateHomeContent(@RequestBody Map<String,Object> patch) {
     patch.keySet().retainAll(service.siteSettings().homeContent().keySet());
     return ApiResponse.ok(service.patchAutomationSite(patch).homeContent());
 }

 private ApiResponse<?> siteView(WebsiteSiteSettings site, AdminPrincipal admin) {
     if (admin.getPermissions().contains("content.read")) return ApiResponse.ok(site);
     var fields = mapper.valueToTree(site);
     ((com.fasterxml.jackson.databind.node.ObjectNode) fields).remove(site.homeContent().keySet());
     return ApiResponse.ok(fields);
 }

 @AdminAccess("site.read")
 @GetMapping("/site")
 public ApiResponse<?> site(@AuthenticationPrincipal AdminPrincipal admin) {
     return siteView(service.siteSettings(), admin);
 }
 @AdminAccess("site.update")
 @PutMapping("/site") public ApiResponse<?> updateSite(@Valid @RequestBody WebsiteSiteSettings r,
         @AuthenticationPrincipal AdminPrincipal admin) {
     if (admin.getRole() != com.lianpayhub.domain.admin.AdminRole.SUPER_ADMIN) r.applyAutomationPatch(service.siteSettings().homeContent());
     return siteView(service.updateSiteSettings(r), admin);
 }
 private WebsiteProduct publish(WebsiteProduct p,boolean publish){return publish?service.productStatus(p.getId(),ContentStatus.PUBLISHED):p;}
 private WebsiteProduct store(WebsiteProduct p,String source,String format,String iconUrl,java.util.List<ProductAction> actions){p.setContentSource(source,formats.normalizeFormat(format));if(actions!=null)p.setActions(actions);return service.setProductIcon(p.getId(),iconUrl);}
 private WebsiteArticle store(WebsiteArticle p,String source,String format){p.setContentSource(source,formats.normalizeFormat(format));return p;}
 private WebsitePage store(WebsitePage p,String source,String format){p.setContentSource(source,formats.normalizeFormat(format));return p;}
 private WebsiteArticle publish(WebsiteArticle p,boolean publish){return publish?service.articleStatus(p.getId(),ContentStatus.PUBLISHED):p;}
 private WebsitePage publish(WebsitePage p,boolean publish){return publish?service.pageStatus(p.getId(),ContentStatus.PUBLISHED):p;}
 public static class ProductRequest { @Size(max=20) public java.util.List<ProductAction> actions;@NotBlank @Size(max=80) @Pattern(regexp="[a-z0-9]+(?:-[a-z0-9]+)*",message="页面地址只能包含小写字母、数字和连字符") public String slug; @Size(max=512) public String iconUrl; public boolean publish; public String appId; @NotBlank public String name; @Size(max=128) public String tagline; public String summary,accentColor,coverUrl,downloadUrl,downloadJson,purchaseUrl,content,contentFormat,mediaJson,previewProject,previewVolume,previewChapter,previewExcerpt,previewInsight,previewChapterTwo,previewExcerptTwo,previewChapterThree,previewExcerptThree,previewBody,previewDraft; public Integer sortOrder;}
 public static class ArticleRequest {@NotBlank @Size(max=80) @Pattern(regexp="[a-z0-9]+(?:-[a-z0-9]+)*",message="页面地址只能包含小写字母、数字和连字符") public String slug; public boolean publish; @NotBlank public String category; @NotBlank public String title; public String excerpt,coverUrl,content,contentFormat,seoTitle,seoDescription;}
 public static class PageRequest {@NotBlank @Size(max=80) @Pattern(regexp="[a-z0-9]+(?:-[a-z0-9]+)*",message="页面地址只能包含小写字母、数字和连字符") public String slug; public boolean publish; @NotBlank public String title; public String excerpt,coverUrl,content,contentFormat,seoTitle,seoDescription; public Integer sortOrder;}
 public static class MediaRequest {public String title,altText,description;}
 public static class StatusRequest {@NotNull public ContentStatus status;} public static class LeadStatusRequest {@NotBlank public String status;}
}

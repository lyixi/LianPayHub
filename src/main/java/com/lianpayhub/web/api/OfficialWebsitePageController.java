package com.lianpayhub.web.api;

import com.lianpayhub.config.AdminPageRoutes;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.domain.website.WebsiteArticle;
import com.lianpayhub.domain.website.WebsitePage;
import com.lianpayhub.domain.website.WebsiteProduct;
import com.lianpayhub.domain.website.WebsiteSiteSettings;
import com.lianpayhub.service.website.WebsiteContentService;
import com.lianpayhub.web.api.dto.PublicWebsiteProduct;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;

@Controller
public class OfficialWebsitePageController {
    private static final DateTimeFormatter SITEMAP_DATE = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final MediaType HTML_UTF8 = new MediaType("text", "html", StandardCharsets.UTF_8);
    private final WebsiteContentService content;
    private final ObjectMapper objectMapper;
    private final String publicBaseUrl;
    private final OfficialWebsitePageCache cache;

    public OfficialWebsitePageController(WebsiteContentService content, ObjectMapper objectMapper,
                                         OfficialWebsitePageCache cache,
                                         @Value("${lianpayhub.website.public-base-url:https://lyixi.com}") String publicBaseUrl) {
        this.content = content;
        this.objectMapper = objectMapper;
        this.cache = cache;
        this.publicBaseUrl = publicBaseUrl.replaceAll("/+$", "");
    }

    @GetMapping(value = "/", produces = MediaType.TEXT_HTML_VALUE)
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ResponseEntity<String> home() {
        return cache.get(OfficialWebsitePageCache.Page.HOME, this::renderHome);
    }

    private ResponseEntity<String> renderHome() {
        WebsiteSiteSettings site = content.siteSettings();
        List<WebsiteProduct> products = content.publicProducts();
        List<WebsiteArticle> articles = content.publicArticles(null);
        String name = site.getName();
        String description = site.getSeoDescription();
        Map<String, Object> organization = jsonLd("Organization");
        organization.put("name", name); organization.put("url", publicBaseUrl); organization.put("email", site.getEmail());
        if(hasText(site.getLogoUrl())) organization.put("logo",absoluteUrl(site.getLogoUrl()));
        return seoPage(text(site.getSeoTitle(),name), description, "/", site.getSocialImageUrl(), "website", organization,
                "<main><h1>" + html(name) + "</h1>" + (hasText(description) ? "<p>" + html(description) + "</p>" : "") + productDirectory(products) + articleDirectory(articles) + "</main>",
                bootstrap("/", site, products, articles, Collections.emptyList()), site);
    }

    @GetMapping(value = "/product/{slug}", produces = MediaType.TEXT_HTML_VALUE)
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ResponseEntity<String> product(@PathVariable String slug) {
        WebsiteProduct product = content.publicProduct(slug);
        WebsiteSiteSettings site = content.siteSettings();
        String path = "/product/" + product.getSlug();
        String description = text(product.getSummary(), product.getTagline());
        Map<String, Object> software = jsonLd("SoftwareApplication");
        software.put("name", product.getName()); software.put("description", description);
        software.put("applicationCategory", "ProductivityApplication");
        software.put("url", absoluteUrl("/product/" + product.getSlug()));
        if (hasText(product.getIconUrl())) software.put("image", absoluteUrl(product.getIconUrl()));
        if (hasText(product.getCoverUrl())) software.put("image", absoluteUrl(product.getCoverUrl()));
        return seoPage(product.getName() + (hasText(product.getTagline()) ? "｜" + product.getTagline() : ""), description, path, product.getCoverUrl(), "website", software, productFallback(product, description),
                bootstrap(path, site, content.publicProducts(), Collections.emptyList(), Collections.emptyList()), site);
    }

    @GetMapping(value = "/news/{slug}", produces = MediaType.TEXT_HTML_VALUE)
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ResponseEntity<String> article(@PathVariable String slug) {
        WebsiteArticle article = content.publicArticle(slug);
        WebsiteSiteSettings site = content.siteSettings();
        String path = "/news/" + article.getSlug();
        String title = text(article.getSeoTitle(), article.getTitle());
        String description = text(article.getSeoDescription(), article.getExcerpt());
        Map<String, Object> articleData = jsonLd("Article");
        articleData.put("headline", article.getTitle()); articleData.put("description", description);
        articleData.put("datePublished", article.getPublishedAt()); articleData.put("dateModified", article.getUpdatedAt());
        articleData.put("mainEntityOfPage", absoluteUrl("/news/" + article.getSlug()));
        articleData.put("author", organizationReference(site)); articleData.put("publisher", organizationReference(site));
        if (hasText(article.getCoverUrl())) articleData.put("image", absoluteUrl(article.getCoverUrl()));
        return seoPage(title, description, path, article.getCoverUrl(), "article", articleData, articleFallback(article, description),
                bootstrap(path, site, content.publicProducts(), Collections.singletonList(article), Collections.emptyList()), site);
    }

    @GetMapping(value = {"/about", "/culture", "/page/{slug}"}, produces = MediaType.TEXT_HTML_VALUE)
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ResponseEntity<String> page(@PathVariable(required = false) String slug,
                                       jakarta.servlet.http.HttpServletRequest request) {
        String pageSlug = hasText(slug) ? slug : request.getRequestURI().substring(1);
        WebsitePage page = content.publicPage(pageSlug);
        WebsiteSiteSettings site = content.siteSettings();
        String title = text(page.getSeoTitle(), page.getTitle() + "｜" + site.getName());
        String description = text(page.getSeoDescription(), page.getExcerpt());
        String publicPath = "about".equals(pageSlug) || "culture".equals(pageSlug) ? "/" + pageSlug : "/page/" + pageSlug;
        Map<String, Object> data = jsonLd("AboutPage");
        data.put("name", page.getTitle()); data.put("description", description);
        data.put("url", absoluteUrl(publicPath)); data.put("isPartOf", organizationReference(site));
        if (hasText(page.getCoverUrl())) data.put("image", absoluteUrl(page.getCoverUrl()));
        return seoPage(title, description, publicPath, page.getCoverUrl(), "website", data,
                pageFallback(page, description),
                bootstrap(publicPath, site, content.publicProducts(), Collections.emptyList(), Collections.singletonList(page)), site);
    }

    @GetMapping(value = {"/product", "/news"}, produces = MediaType.TEXT_HTML_VALUE)
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ResponseEntity<String> directory(jakarta.servlet.http.HttpServletRequest request) {
        boolean news = request.getRequestURI().startsWith("/news");
        return cache.get(news ? OfficialWebsitePageCache.Page.NEWS : OfficialWebsitePageCache.Page.PRODUCTS,
                () -> renderDirectory(news));
    }

    private ResponseEntity<String> renderDirectory(boolean news) {
        WebsiteSiteSettings site=content.siteSettings();
        String heading=news?site.getNewsHeading():site.getProductsHeading();
        String description=news?site.getNewsIntro():site.getProductsIntro();
        List<WebsiteProduct> products = content.publicProducts();
        List<WebsiteArticle> articles = news ? content.publicArticles(null) : Collections.emptyList();
        String path = news ? "/news" : "/product";
        return seoPage((hasText(heading)?heading+"｜":"")+site.getName(),description,
                path,null,"website",null,
                "<main>" + (hasText(heading) ? "<h1>" + html(heading) + "</h1>" : "")
                        + (news ? articleDirectory(articles) : productDirectory(products)) + "</main>",
                bootstrap(path, site, products, articles, Collections.emptyList()), site);
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<String> pageError(BusinessException exception) {
        int status = exception.errorCode().code();
        String title = status == 404 ? "页面不存在" : "页面暂时无法访问";
        return ResponseEntity.status(status).contentType(HTML_UTF8).header("X-Robots-Tag", "noindex")
                .body("<!doctype html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\"><meta name=\"robots\" content=\"noindex\"><title>"
                        + title + "</title></head><body><main><h1>" + title + "</h1><a href=\"/\">返回首页</a></main></body></html>");
    }

    @GetMapping("/contact") public String contact() { return "redirect:/#contact"; }
    @GetMapping({"/admin", "/admin/", AdminPageRoutes.TAB, AdminPageRoutes.TAB + "/"})
    public String websiteAdmin() {
        return "forward:/website-admin/index.html";
    }

    @GetMapping(value = "/robots.txt", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> robots() {
        String body = "User-agent: *\nAllow: /\nAllow: /api/site/v1/\nDisallow: /admin\nDisallow: /console\nDisallow: /api/\nSitemap: " + publicBaseUrl + "/sitemap.xml\n";
        return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).body(body);
    }

    @GetMapping(value = "/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<String> sitemap() {
        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?><urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">");
        appendUrl(xml, "/", null, "1.0"); appendUrl(xml, "/product", null, "0.8"); appendUrl(xml, "/news", null, "0.8");
        for (WebsiteProduct product : content.publicProducts()) appendUrl(xml, "/product/" + product.getSlug(), product.getUpdatedAt(), "0.9");
        for (WebsiteArticle article : content.publicArticles(null)) appendUrl(xml, "/news/" + article.getSlug(), article.getUpdatedAt(), "0.7");
        for (WebsitePage page : content.publicPages()) appendUrl(xml, "about".equals(page.getSlug()) || "culture".equals(page.getSlug()) ? "/" + page.getSlug() : "/page/" + page.getSlug(), page.getUpdatedAt(), "0.7");
        xml.append("</urlset>");
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_XML).body(xml.toString());
    }

    @GetMapping(value = "/site.webmanifest", produces = "application/manifest+json")
    public ResponseEntity<String> manifest() {
        WebsiteSiteSettings site=content.siteSettings();
        Map<String,Object> manifest=new LinkedHashMap<>();
        manifest.put("name",site.getName());manifest.put("short_name",text(site.getBrandName(),site.getName()));
        manifest.put("lang","zh-CN");manifest.put("start_url","/");manifest.put("display","standalone");
        manifest.put("background_color","#f8f7f3");manifest.put("theme_color","forest".equals(site.getThemeKey())?"#283e37":"#333333");
        if(hasText(site.getFaviconUrl())){Map<String,Object> icon=new LinkedHashMap<>();icon.put("src",site.getFaviconUrl());manifest.put("icons",java.util.Collections.singletonList(icon));}
        return ResponseEntity.ok().contentType(MediaType.valueOf("application/manifest+json")).body(json(manifest));
    }

    // Select the shell before body parsing; API latency must not expose the text fallback.
    private ResponseEntity<String> seoPage(String title, String description, String path, String image, String type,
                                           Map<String, Object> structuredData, String fallback, String bootstrap,
                                           WebsiteSiteSettings site) {
        if(!hasText(image))image=site.getSocialImageUrl();
        String page = websiteShell()
                .replaceAll("(?s)<title>.*?</title>", "")
                .replaceAll("<meta name=\"description\"[^>]*>", "")
                .replaceAll("<link rel=\"canonical\"[^>]*>", "").replaceAll("<meta property=\"og:[^>]*>", "").replaceAll("<meta name=\"twitter:[^>]*>", "");
        page=page.replaceAll("<link rel=\"(?:icon|shortcut icon|apple-touch-icon)\"[^>]*>", "")
                .replaceAll("<meta name=\"keywords\"[^>]*>", "");
        String canonical = absoluteUrl(path);
        StringBuilder head = new StringBuilder("<title>").append(html(title)).append("</title><meta name=\"description\" content=\"").append(html(description)).append("\"/><link rel=\"canonical\" href=\"").append(html(canonical)).append("\"/>");
        meta(head, "property", "og:type", type); meta(head, "property", "og:locale", "zh_CN"); meta(head, "property", "og:site_name", site.getName());
        if(hasText(site.getSeoKeywords()))meta(head,"name","keywords",site.getSeoKeywords());
        if(hasText(site.getFaviconUrl()))head.append("<link rel=\"icon\" href=\"").append(html(site.getFaviconUrl())).append("\"/><link rel=\"apple-touch-icon\" href=\"").append(html(site.getFaviconUrl())).append("\"/>");
        meta(head, "property", "og:title", title); meta(head, "property", "og:description", description); meta(head, "property", "og:url", canonical);
        meta(head, "name", "twitter:card", hasText(image) ? "summary_large_image" : "summary"); meta(head, "name", "twitter:title", title); meta(head, "name", "twitter:description", description);
        if (hasText(image)) { meta(head, "property", "og:image", absoluteUrl(image)); meta(head, "name", "twitter:image", absoluteUrl(image)); }
        if (structuredData != null) head.append("<script type=\"application/ld+json\">").append(json(structuredData)).append("</script>");
        head.append("<script>document.documentElement.setAttribute('data-site-js','true')</script>");
        head.append("<style>html:not([data-site-js]) body > :not(#seo-content):not(script),"
                + "html[data-site-failed] body > :not(#seo-content):not(script){display:none!important}"
                + "html[data-site-js]:not([data-site-failed]) #seo-content{display:none}"
                + "#seo-content{max-width:1120px;margin:auto;padding:48px 24px;line-height:1.8;overflow-wrap:anywhere}"
                + "#seo-content img{max-width:100%;height:auto}#seo-content table{display:block;overflow:auto}"
                + "#seo-content a{text-decoration:underline}</style>");
        head.append("<script id=\"site-bootstrap\" type=\"application/json\">").append(bootstrap).append("</script>");
        String html = page.replace("<html ","<html data-site-theme=\""+("forest".equals(site.getThemeKey())?"forest":"graphite")
                +"\" data-markdown-theme=\""+html(site.getMarkdownTheme())+"\" ").replace("</head>", head + "</head>");
        if (hasText(fallback)) html = html.replace("</body>", "<div id=\"seo-content\"><nav><a href=\"/\">首页</a> · <a href=\"/product\">产品</a> · <a href=\"/news\">动态</a></nav>" + fallback + "</div></body>");
        return ResponseEntity.ok().contentType(HTML_UTF8).body(html);
    }

    /** Same public projections as /api/site/v1; never embed internal product appId or drafts. */
    private String bootstrap(String path, WebsiteSiteSettings site, List<WebsiteProduct> products,
                             List<WebsiteArticle> articles, List<WebsitePage> pages) {
        Map<String,Object> initial=new LinkedHashMap<>();
        initial.put("path",path);
        initial.put("site",site);
        initial.put("products", products.stream().map(PublicWebsiteProduct::from).collect(Collectors.toList()));
        initial.put("articles", articles);
        initial.put("pages", pages);
        try {
            // An inert JSON script still needs HTML-safe escaping: </script> must not terminate it.
            return objectMapper.writeValueAsString(initial).replace("&","\\u0026").replace("<","\\u003c").replace(">","\\u003e")
                    .replace("\u2028","\\u2028").replace("\u2029","\\u2029");
        } catch(JsonProcessingException exception) { throw new IllegalStateException("无法生成首屏数据",exception); }
    }

    private String websiteShell() {
        try (java.io.InputStream stream = OfficialWebsitePageCache.SHELL.getInputStream()) {
            return StreamUtils.copyToString(stream, StandardCharsets.UTF_8);
        } catch (IOException exception) { throw new IllegalStateException("官网静态页面不存在，请先构建并部署前端", exception); }
    }
    private Map<String, Object> jsonLd(String type) { Map<String, Object> data = new LinkedHashMap<>(); data.put("@context", "https://schema.org"); data.put("@type", type); return data; }
    private Map<String, Object> organizationReference(WebsiteSiteSettings site) { Map<String, Object> data = new LinkedHashMap<>(); data.put("@type", "Organization"); data.put("name", site.getName()); data.put("url", publicBaseUrl); return data; }
    private String productFallback(WebsiteProduct product, String description) {
        StringBuilder fallback = new StringBuilder("<main id=\"seo-product-fallback\"><article><h1>")
                .append(html(product.getName())).append("</h1>");
        if(hasText(description))fallback.append("<p>").append(html(description)).append("</p>");
        if (hasText(product.getCoverUrl())) fallback.append("<img src=\"").append(html(absoluteUrl(product.getCoverUrl()))).append("\" alt=\"").append(html(product.getName())).append(" 产品界面\"/>");
        appendTextSection(fallback, "产品介绍", product.getContent());
        java.util.List<com.lianpayhub.domain.website.ProductAction> actions=product.getActions();
        if (actions.stream().anyMatch(action -> com.lianpayhub.domain.website.ProductActions.safeUrl(action.url))) {
            fallback.append("<section><h2>产品链接</h2><ul>");
            for(com.lianpayhub.domain.website.ProductAction action:actions)if(com.lianpayhub.domain.website.ProductActions.safeUrl(action.url))
                fallback.append("<li><a href=\"").append(html(action.url)).append("\" target=\"_blank\" rel=\"noopener noreferrer\">").append(html(action.label)).append("</a></li>");
            fallback.append("</ul></section>");
        }
        return fallback.append("</article></main>").toString();
    }
    private boolean safeDownloadUrl(String url) {
        if (!hasText(url)) return false;
        try {
            java.net.URI uri = new java.net.URI(url);
            if (url.startsWith("/") && !url.startsWith("//") && uri.getRawAuthority() == null) return true;
            return ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme())) && uri.getHost() != null;
        } catch (java.net.URISyntaxException exception) { return false; }
    }
    private String articleFallback(WebsiteArticle article, String description) {
        StringBuilder fallback = new StringBuilder("<main id=\"seo-article-fallback\"><article><h1>")
                .append(html(article.getTitle())).append("</h1>");
        if(hasText(description))fallback.append("<p>").append(html(description)).append("</p>");
        if (article.getPublishedAt() != null) fallback.append("<time datetime=\"").append(article.getPublishedAt()).append("\">").append(article.getPublishedAt().toLocalDate()).append("</time>");
        if (hasText(article.getCoverUrl())) fallback.append("<img src=\"").append(html(absoluteUrl(article.getCoverUrl()))).append("\" alt=\"").append(html(article.getTitle())).append("\"/>");
        appendTextSection(fallback, "正文", article.getContent());
        return fallback.append("</article></main>").toString();
    }
    private String pageFallback(WebsitePage page, String description) {
        StringBuilder fallback = new StringBuilder("<main id=\"seo-page-fallback\"><article><h1>")
                .append(html(page.getTitle())).append("</h1>");
        if(hasText(description))fallback.append("<p>").append(html(description)).append("</p>");
        appendTextSection(fallback, "页面内容", page.getContent());
        return fallback.append("</article></main>").toString();
    }

    private String articleDirectory(List<WebsiteArticle> articles) {
        StringBuilder links = new StringBuilder("<section><h2>产品动态</h2><ul>");
        for (WebsiteArticle article : articles) {
            appendDirectoryItem(links, "/news/" + article.getSlug(), article.getTitle(), article.getExcerpt());
        }
        return links.append("</ul></section>").toString();
    }

    private String productDirectory(List<WebsiteProduct> products) {
        StringBuilder links = new StringBuilder("<section><h2>全部产品</h2><ul>");
        for (WebsiteProduct product : products) {
            appendDirectoryItem(links, "/product/" + product.getSlug(), product.getName(), text(product.getSummary(), product.getTagline()));
        }
        return links.append("</ul></section>").toString();
    }

    private void appendDirectoryItem(StringBuilder target, String path, String title, String description) {
        target.append("<li><a href=\"").append(html(path)).append("\">").append(html(title)).append("</a><p>").append(html(description)).append("</p></li>");
    }

    private void appendTextSection(StringBuilder target, String heading, String richText) {
        if (!hasText(richText)) return;
        String markup = richText.matches("(?s).*<[a-zA-Z][^>]*>.*") ? richText : "<p>" + html(richText).replace("\n", "<br>") + "</p>";
        String safe = Jsoup.clean(markup, publicBaseUrl, Safelist.basicWithImages()
                .addTags("h1", "h2", "h3", "h4", "h5", "h6", "table", "thead", "tbody", "tfoot", "tr", "th", "td", "hr")
                .addAttributes("th", "colspan", "rowspan").addAttributes("td", "colspan", "rowspan")
                .addEnforcedAttribute("a", "rel", "noopener noreferrer"));
        target.append("<section><h2>").append(html(heading)).append("</h2>").append(safe).append("</section>");
    }
    private String json(Map<String, Object> value) { try { return objectMapper.writeValueAsString(value).replace("</", "<\\/"); } catch (JsonProcessingException exception) { throw new IllegalStateException("无法生成结构化数据", exception); } }
    private void meta(StringBuilder target, String key, String name, String value) { target.append("<meta ").append(key).append("=\"").append(html(name)).append("\" content=\"").append(html(value)).append("\"/>"); }
    private void appendUrl(StringBuilder xml, String path, LocalDateTime updatedAt, String priority) { xml.append("<url><loc>").append(xml(absoluteUrl(path))).append("</loc>"); if (updatedAt != null) xml.append("<lastmod>").append(updatedAt.toLocalDate().format(SITEMAP_DATE)).append("</lastmod>"); xml.append("<changefreq>weekly</changefreq><priority>").append(priority).append("</priority></url>"); }
    private String absoluteUrl(String value) { if (!hasText(value)) return null; return value.startsWith("http://") || value.startsWith("https://") ? value : publicBaseUrl + (value.startsWith("/") ? value : "/" + value); }
    private static boolean hasText(String value) { return value != null && !value.trim().isEmpty(); }
    private static String text(String value, String fallback) { return hasText(value) ? value.trim() : fallback; }
    private static String html(String value) { return value == null ? "" : value.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;"); }
    private static String xml(String value) { return html(value).replace("'", "&apos;"); }
}

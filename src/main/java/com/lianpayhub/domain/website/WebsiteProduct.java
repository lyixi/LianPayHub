package com.lianpayhub.domain.website;

import com.lianpayhub.domain.BaseEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "website_product", indexes = {@Index(name = "uk_website_product_slug", columnList = "slug", unique = true)})
public class WebsiteProduct extends BaseEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, length = 80) private String slug;
    @Column(name = "app_id", length = 64) private String appId;
    @Column(nullable = false, length = 128) private String name;
    @Column(nullable = false, length = 128) private String tagline;
    @Column(length = 512) private String summary;
    @Column(name = "accent_color", length = 16) private String accentColor;
    @Column(name = "cover_url", length = 512) private String coverUrl;
    @Column(name = "icon_url", length = 512) private String iconUrl;
    @Column(name = "download_url", length = 512) private String downloadUrl;
    @Column(name = "purchase_url", length = 512) private String purchaseUrl;
    @Column(columnDefinition = "MEDIUMTEXT") private String content;
    @Column(name = "content_source", columnDefinition = "MEDIUMTEXT") private String contentSource;
    @Column(name = "content_format", length = 16) private String contentFormat = "HTML";
    @Column(name = "media_json", columnDefinition = "TEXT") private String mediaJson;
    @Column(name = "download_json", columnDefinition = "TEXT") private String downloadJson;
    @Column(name = "actions_json", columnDefinition = "TEXT") private String actionsJson;
    @Column(name = "preview_project", length = 128) private String previewProject;
    @Column(name = "preview_volume", length = 128) private String previewVolume;
    @Column(name = "preview_chapter", length = 128) private String previewChapter;
    @Column(name = "preview_excerpt", length = 600) private String previewExcerpt;
    @Column(name = "preview_insight", length = 600) private String previewInsight;
    @Column(name = "preview_chapter_two", length = 128) private String previewChapterTwo;
    @Column(name = "preview_excerpt_two", length = 600) private String previewExcerptTwo;
    @Column(name = "preview_chapter_three", length = 128) private String previewChapterThree;
    @Column(name = "preview_excerpt_three", length = 600) private String previewExcerptThree;
    @Column(name = "preview_body", length = 800) private String previewBody;
    @Column(name = "preview_draft", length = 600) private String previewDraft;
    @Column(name = "sort_order", nullable = false) private Integer sortOrder = 0;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16) private ContentStatus status = ContentStatus.DRAFT;
    protected WebsiteProduct() {}
    public WebsiteProduct(String slug, String appId, String name, String tagline, String summary, String accentColor, String coverUrl, String downloadUrl, String purchaseUrl, String content, Integer sortOrder) { this.slug=slug; this.appId=appId; this.name=name; this.tagline=tagline==null?"":tagline.trim(); this.summary=summary; this.accentColor=accentColor; this.coverUrl=coverUrl; this.downloadUrl=downloadUrl; this.purchaseUrl=purchaseUrl; this.content=content; this.sortOrder=sortOrder == null ? 0 : sortOrder; }
    public Long getId(){return id;} public String getSlug(){return slug;} public String getAppId(){return appId;} public String getName(){return name;} public String getTagline(){return tagline;} public String getSummary(){return summary;} public String getAccentColor(){return accentColor;} public String getCoverUrl(){return coverUrl;} public String getDownloadUrl(){return downloadUrl;} public String getDownloadJson(){return downloadJson;} public String getPurchaseUrl(){return purchaseUrl;} public String getContent(){return recoveredHtml == null ? content : recoveredHtml;} public String getContentSource(){return recoveredHtml == null ? contentSource : null;} public String getContentFormat(){return recoveredHtml != null || contentFormat == null ? "HTML" : contentFormat;} public String getMediaJson(){return mediaJson;} public Integer getSortOrder(){return sortOrder;} public ContentStatus getStatus(){return status;}
    // Older admin clients submitted rendered HTML as Markdown on every drag.
    // Expose the recovered rendering for reading/editing without rewriting stored fields.
    @Transient private String recoveredHtml;
    private static final String MARKDOWN_ROOT = "<div class=\"markdown-body\">";

    public static boolean isRenderedMarkdown(String value) {
        return value != null && value.startsWith(MARKDOWN_ROOT) && value.endsWith("</div>");
    }

    @PostLoad
    void recoverLegacyContent() {
        recoveredHtml = null;
        if (!"MARKDOWN".equals(contentFormat) || !isRenderedMarkdown(contentSource)
                || content == null || !content.startsWith(MARKDOWN_ROOT + "<p>&lt;div class=&quot;markdown-body&quot;&gt;")) return;
        String html = contentSource;
        String prefix = MARKDOWN_ROOT + "<p>";
        String suffix = "</p>\n</div>";
        for (int depth = 0; depth < 16 && html.startsWith(prefix + "&lt;div class=&quot;markdown-body&quot;&gt;"); depth++) {
            if (!html.endsWith(suffix)) return;
            String escaped = html.substring(prefix.length(), html.length() - suffix.length());
            if (escaped.contains("<")) return;
            html = org.jsoup.parser.Parser.unescapeEntities(escaped, false);
            if (!isRenderedMarkdown(html)) return;
        }
        if (html.startsWith(prefix + "&lt;div class=&quot;markdown-body&quot;&gt;")) return;
        recoveredHtml = org.jsoup.Jsoup.clean(html, "https://example.invalid/", org.jsoup.safety.Safelist.relaxed()
                .addTags("del", "s", "hr").addAttributes("div", "class").addAttributes("code", "class")
                .addProtocols("img", "src", "https").preserveRelativeLinks(true),
                new org.jsoup.nodes.Document.OutputSettings().prettyPrint(false));
    }

    public void setContentSource(String source, String format){this.contentSource=source;this.contentFormat=format;}
    public String getIconUrl(){return iconUrl;}
    public java.util.List<ProductAction> getActions(){return ProductActions.read(actionsJson,downloadJson,downloadUrl,purchaseUrl);}
    public void setActions(java.util.List<ProductAction> actions){this.actionsJson=ProductActions.encode(actions);}
    public void setIconUrl(String iconUrl){this.iconUrl=iconUrl;}
    public void update(String appId,String name,String tagline,String summary,String accentColor,String coverUrl,String downloadUrl,String downloadJson,String purchaseUrl,String content,String mediaJson,Integer sortOrder){this.appId=appId;this.name=name;this.tagline=tagline==null?"":tagline.trim();this.summary=summary;this.accentColor=accentColor;this.coverUrl=coverUrl;this.downloadUrl=downloadUrl;this.downloadJson=downloadJson;this.purchaseUrl=purchaseUrl;this.recoveredHtml=null;this.content=content;this.mediaJson=mediaJson;this.sortOrder=sortOrder == null?0:sortOrder;}
    public void updatePreview(String project,String volume,String chapter,String excerpt,String insight){this.previewProject=project;this.previewVolume=volume;this.previewChapter=chapter;this.previewExcerpt=excerpt;this.previewInsight=insight;}
    public void updatePreviewDetails(String chapterTwo,String excerptTwo,String chapterThree,String excerptThree,String body,String draft){this.previewChapterTwo=chapterTwo;this.previewExcerptTwo=excerptTwo;this.previewChapterThree=chapterThree;this.previewExcerptThree=excerptThree;this.previewBody=body;this.previewDraft=draft;}
    public void initializePreviewDefaults(String project,String volume,String chapter,String excerpt,String insight,String chapterTwo,String excerptTwo,String chapterThree,String excerptThree,String body,String draft){
        if(this.previewProject==null)this.previewProject=project;if(this.previewVolume==null)this.previewVolume=volume;
        if(this.previewChapter==null)this.previewChapter=chapter;if(this.previewExcerpt==null)this.previewExcerpt=excerpt;
        if(this.previewInsight==null)this.previewInsight=insight;if(this.previewChapterTwo==null)this.previewChapterTwo=chapterTwo;
        if(this.previewExcerptTwo==null)this.previewExcerptTwo=excerptTwo;if(this.previewChapterThree==null)this.previewChapterThree=chapterThree;
        if(this.previewExcerptThree==null)this.previewExcerptThree=excerptThree;if(this.previewBody==null)this.previewBody=body;
        if(this.previewDraft==null)this.previewDraft=draft;
    }
    public String getPreviewProject(){return previewProject;} public String getPreviewVolume(){return previewVolume;} public String getPreviewChapter(){return previewChapter;} public String getPreviewExcerpt(){return previewExcerpt;} public String getPreviewInsight(){return previewInsight;}
    public String getPreviewChapterTwo(){return previewChapterTwo;} public String getPreviewExcerptTwo(){return previewExcerptTwo;}
    public String getPreviewChapterThree(){return previewChapterThree;} public String getPreviewExcerptThree(){return previewExcerptThree;}
    public String getPreviewBody(){return previewBody;} public String getPreviewDraft(){return previewDraft;}
    public void changeStatus(ContentStatus status){this.status=status;}
}

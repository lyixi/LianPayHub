package com.lianpayhub.domain.website;

import com.lianpayhub.domain.BaseEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "website_site_settings")
public class WebsiteSiteSettings extends BaseEntity {
    @Id private Long id;
    @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=80)
    @Column(nullable=false,length=80) private String name;
    @Column(name="english_name",length=120) private String englishName;
    @Column(name="hero_eyebrow",length=120) private String heroEyebrow;
    @Column(name="hero_title",length=160) private String heroTitle;
    @Column(name="hero_accent_title",length=160) private String heroAccentTitle;
    @Column(name="hero_description",length=600) private String heroDescription;
    @Column(name="hero_location",length=120) private String heroLocation;
    @Column(name="product_count_description",length=120) private String productCountDescription;
    @Column(name="years_description",length=120) private String yearsDescription;
    @Column(name="products_heading",length=200) private String productsHeading;
    @Column(name="products_intro",length=600) private String productsIntro;
    @Column(name="system_heading",length=200) private String systemHeading;
    @Column(name="system_intro",length=600) private String systemIntro;
    @Column(name="system_cta_label",length=120) private String systemCtaLabel;
    @Column(name="system_core_eyebrow",length=80) private String systemCoreEyebrow;
    @Column(name="system_core_title",length=120) private String systemCoreTitle;
    @Column(name="system_core_meta",length=160) private String systemCoreMeta;
    @Column(name="system_node_one_title",length=80) private String systemNodeOneTitle;
    @Column(name="system_node_one_meta",length=80) private String systemNodeOneMeta;
    @Column(name="system_node_two_title",length=80) private String systemNodeTwoTitle;
    @Column(name="system_node_two_meta",length=80) private String systemNodeTwoMeta;
    @Column(name="system_node_three_title",length=80) private String systemNodeThreeTitle;
    @Column(name="system_node_three_meta",length=80) private String systemNodeThreeMeta;
    @Column(name="journal_heading",length=200) private String journalHeading;
    @Column(name="company_heading",length=240) private String companyHeading;
    @Column(name="company_description",length=800) private String companyDescription;
    @Column(name="principle_one_title",length=80) private String principleOneTitle;
    @Column(name="principle_one_description",length=240) private String principleOneDescription;
    @Column(name="principle_two_title",length=80) private String principleTwoTitle;
    @Column(name="principle_two_description",length=240) private String principleTwoDescription;
    @Column(name="principle_three_title",length=80) private String principleThreeTitle;
    @Column(name="principle_three_description",length=240) private String principleThreeDescription;
    @Column(name="contact_heading",length=200) private String contactHeading;
    @Column(name="contact_description",length=600) private String contactDescription;
    @Column(name="contact_eyebrow",length=120) private String contactEyebrow;
    @Column(length=160) private String email;
    @Column(name="product_count_label",length=40) private String productCountLabel;
    @Column(name="years_label",length=40) private String yearsLabel;
    @Column(name="featured_product_slug",length=80) private String featuredProductSlug;
    @Column(name="hero_carousel_json",columnDefinition="TEXT") private String heroCarouselJson;
    @Column(name="company_principles_json",columnDefinition="TEXT") private String companyPrinciplesJson;
    @Column(name="footer_copyright",length=160) private String footerCopyright;
    @Column(name="icp_number",length=80) private String icpNumber;
    @Column(name="theme_key",length=32) private String themeKey = "graphite";
    @Column(name="markdown_theme",length=32,nullable=false) private String markdownTheme = "classic";

    @Column(name="brand_name",length=80) private String brandName = "懒一夕";
    @Column(name="logo_url",length=512) private String logoUrl = "/brand/favicon.png";
    @Column(name="favicon_url",length=512) private String faviconUrl = "/brand/favicon.png";
    @Column(name="seo_title",length=200) private String seoTitle = "";
    @Column(name="seo_description",length=600) private String seoDescription = "";
    @Column(name="seo_keywords",length=600) private String seoKeywords = "";
    @Column(name="social_image_url",length=512) private String socialImageUrl = "";
    @Column(name="footer_signature",length=160) private String footerSignature = "LYIXI · HANGZHOU";
    @Column(name="hero_action_label",length=80) private String heroActionLabel = "了解更多";
    @Column(name="product_action_label",length=80) private String productActionLabel = "了解产品";
    @Column(name="company_action_label",length=80) private String companyActionLabel = "了解公司";
    @Column(name="journal_action_label",length=80) private String journalActionLabel = "全部文章";
    @Column(name="contact_action_label",length=80) private String contactActionLabel = "写信给我们";
    @Column(name="news_heading",length=200) private String newsHeading = "产品如何生长，我们如何判断。";
    @Column(name="news_intro",length=600) private String newsIntro = "";
    @Column(name="products_empty_title",length=200) private String productsEmptyTitle = "产品正在整理中。";
    @Column(name="journal_empty_title",length=200) private String journalEmptyTitle = "文章即将更新";
    @Column(name="journal_empty_description",length=600) private String journalEmptyDescription = "产品进展与团队动态将在这里持续发布。";
    @Column(name="footer_products_heading",length=80) private String footerProductsHeading = "产品";
    @Column(name="footer_links_heading",length=80) private String footerLinksHeading = "公司";
    @Column(name="footer_contact_heading",length=80) private String footerContactHeading = "联系";
    @Column(name="footer_all_products_label",length=80) private String footerAllProductsLabel = "查看全部产品";
    @Column(name="navigation_json",columnDefinition="TEXT") private String navigationJson = "[{\"label\":\"产品\",\"url\":\"/#products\"},{\"label\":\"公司\",\"url\":\"/about\"},{\"label\":\"动态\",\"url\":\"/news\"},{\"label\":\"联系\",\"url\":\"/#contact\"}]";
    @Column(name="footer_links_json",columnDefinition="TEXT") private String footerLinksJson = "[{\"label\":\"关于我们\",\"url\":\"/about\"},{\"label\":\"企业文化\",\"url\":\"/culture\"},{\"label\":\"新闻动态\",\"url\":\"/news\"}]";

    protected WebsiteSiteSettings() {}

    public WebsiteSiteSettings(Long id) { this.id = id; }

    public java.util.Map<String,Object> homeContent() {
        var values = new java.util.LinkedHashMap<String,Object>();
        values.put("heroTitle", heroTitle);
        values.put("heroDescription", heroDescription);
        values.put("featuredProductSlug", featuredProductSlug);
        values.put("productsHeading", productsHeading);
        values.put("productsIntro", productsIntro);
        values.put("journalHeading", journalHeading);
        values.put("companyHeading", companyHeading);
        values.put("companyDescription", companyDescription);
        values.put("heroCarouselJson", heroCarouselJson);
        values.put("companyPrinciplesJson", companyPrinciplesJson);
        return values;
    }

    public void applyAutomationPatch(java.util.Map<String,Object> patch) {
        for (java.util.Map.Entry<String,Object> entry : patch.entrySet()) {
            if (entry.getValue() != null && !(entry.getValue() instanceof String))
                throw new com.lianpayhub.common.error.BusinessException(com.lianpayhub.common.error.ErrorCode.BAD_REQUEST, "站点字段必须是文本");
            String value = (String) entry.getValue();
            try {
                java.lang.reflect.Field field=WebsiteSiteSettings.class.getDeclaredField(entry.getKey());
                if(field.getType()!=String.class)throw new NoSuchFieldException();
                Column column=field.getAnnotation(Column.class);
                if(value==null&&column!=null&&!column.nullable())throw new IllegalArgumentException("必填字段不能为空");
                if(value!=null&&column!=null&&column.columnDefinition().isEmpty()&&value.length()>column.length())throw new IllegalArgumentException("字段过长");
                if("markdownTheme".equals(entry.getKey()))value=normalizeMarkdownTheme(value);
                if("themeKey".equals(entry.getKey())&&!java.util.Arrays.asList("forest","graphite").contains(value))throw new IllegalArgumentException("主题无效");
                if(("heroCarouselJson".equals(entry.getKey())||"companyPrinciplesJson".equals(entry.getKey()))&&value!=null&&!value.trim().isEmpty()){
                    if(!new com.fasterxml.jackson.databind.ObjectMapper().readTree(value).isArray())throw new IllegalArgumentException("需要 JSON 数组");
                }
                validateDisplayField(entry.getKey(),value);
                field.set(this,value);
            } catch(Exception ex){throw new com.lianpayhub.common.error.BusinessException(com.lianpayhub.common.error.ErrorCode.BAD_REQUEST,"站点字段无效："+entry.getKey());}
        }
    }

    public void update(String name,String englishName,String heroEyebrow,String heroTitle,String heroAccentTitle,
                       String heroDescription,String productsHeading,String productsIntro,String systemHeading,
                       String systemIntro,String journalHeading,String companyHeading,String companyDescription,
                       String contactHeading,String contactDescription,String email,String productCountLabel,
                       String yearsLabel,String featuredProductSlug,String heroLocation,String productCountDescription,
                       String yearsDescription,String systemCtaLabel,String systemCoreEyebrow,String systemCoreTitle,
                       String systemCoreMeta,String systemNodeOneTitle,String systemNodeOneMeta,String systemNodeTwoTitle,
                       String systemNodeTwoMeta,String systemNodeThreeTitle,String systemNodeThreeMeta,
                       String principleOneTitle,String principleOneDescription,String principleTwoTitle,
                       String principleTwoDescription,String principleThreeTitle,String principleThreeDescription,
                       String contactEyebrow,String footerCopyright,String icpNumber,String themeKey) {
        this.name=name;this.englishName=englishName;this.heroEyebrow=heroEyebrow;this.heroTitle=heroTitle;
        this.heroAccentTitle=heroAccentTitle;this.heroDescription=heroDescription;this.productsHeading=productsHeading;
        this.productsIntro=productsIntro;this.systemHeading=systemHeading;this.systemIntro=systemIntro;
        this.journalHeading=journalHeading;this.companyHeading=companyHeading;this.companyDescription=companyDescription;
        this.contactHeading=contactHeading;this.contactDescription=contactDescription;this.email=email;
        this.productCountLabel=productCountLabel;this.yearsLabel=yearsLabel;this.featuredProductSlug=featuredProductSlug;
        this.heroLocation=heroLocation;this.productCountDescription=productCountDescription;this.yearsDescription=yearsDescription;
        this.systemCtaLabel=systemCtaLabel;this.systemCoreEyebrow=systemCoreEyebrow;this.systemCoreTitle=systemCoreTitle;
        this.systemCoreMeta=systemCoreMeta;this.systemNodeOneTitle=systemNodeOneTitle;this.systemNodeOneMeta=systemNodeOneMeta;
        this.systemNodeTwoTitle=systemNodeTwoTitle;this.systemNodeTwoMeta=systemNodeTwoMeta;
        this.systemNodeThreeTitle=systemNodeThreeTitle;this.systemNodeThreeMeta=systemNodeThreeMeta;
        this.principleOneTitle=principleOneTitle;this.principleOneDescription=principleOneDescription;
        this.principleTwoTitle=principleTwoTitle;this.principleTwoDescription=principleTwoDescription;
        this.principleThreeTitle=principleThreeTitle;this.principleThreeDescription=principleThreeDescription;
        this.contactEyebrow=contactEyebrow;this.footerCopyright=footerCopyright;this.icpNumber=icpNumber;
        this.themeKey = "forest".equals(themeKey) ? "forest" : "graphite";
    }

    private static void validateDisplayField(String name,String value) throws Exception {
        if ("name".equals(name) && (value==null || value.trim().isEmpty())) throw new IllegalArgumentException("公司名称不能为空");
        if (java.util.Arrays.asList("logoUrl","faviconUrl","socialImageUrl").contains(name) && value!=null && !value.trim().isEmpty()
                && !ProductActions.safeUrl(value)) throw new IllegalArgumentException("图片地址无效");
        if ("navigationJson".equals(name) || "footerLinksJson".equals(name)) {
            if (value==null || value.trim().isEmpty()) return;
            com.fasterxml.jackson.databind.JsonNode items=new com.fasterxml.jackson.databind.ObjectMapper().readTree(value);
            if (!items.isArray() || items.size()>20) throw new IllegalArgumentException("最多 20 个链接");
            for (com.fasterxml.jackson.databind.JsonNode item:items) {
                if (!item.isObject() || !item.path("label").isTextual() || item.path("label").asText().trim().isEmpty()
                        || item.path("label").asText().length()>80 || !item.path("url").isTextual()
                        || item.path("url").asText().length()>2048 || !ProductActions.safeUrl(item.path("url").asText()))
                    throw new IllegalArgumentException("链接标题或地址无效");
            }
        }
    }

    public void copyDisplaySettings(WebsiteSiteSettings input) {
        java.util.Map<String,Object> patch=new java.util.LinkedHashMap<>();
        patch.put("brandName",input.getBrandName());
        patch.put("logoUrl",input.getLogoUrl());
        patch.put("faviconUrl",input.getFaviconUrl());
        patch.put("seoTitle",input.getSeoTitle());
        patch.put("seoDescription",input.getSeoDescription());
        patch.put("seoKeywords",input.getSeoKeywords());
        patch.put("socialImageUrl",input.getSocialImageUrl());
        patch.put("footerSignature",input.getFooterSignature());
        patch.put("heroActionLabel",input.getHeroActionLabel());
        patch.put("productActionLabel",input.getProductActionLabel());
        patch.put("companyActionLabel",input.getCompanyActionLabel());
        patch.put("journalActionLabel",input.getJournalActionLabel());
        patch.put("contactActionLabel",input.getContactActionLabel());
        patch.put("newsHeading",input.getNewsHeading());
        patch.put("newsIntro",input.getNewsIntro());
        patch.put("productsEmptyTitle",input.getProductsEmptyTitle());
        patch.put("journalEmptyTitle",input.getJournalEmptyTitle());
        patch.put("journalEmptyDescription",input.getJournalEmptyDescription());
        patch.put("footerProductsHeading",input.getFooterProductsHeading());
        patch.put("footerLinksHeading",input.getFooterLinksHeading());
        patch.put("footerContactHeading",input.getFooterContactHeading());
        patch.put("footerAllProductsLabel",input.getFooterAllProductsLabel());
        patch.put("navigationJson",input.getNavigationJson());
        patch.put("footerLinksJson",input.getFooterLinksJson());
        applyAutomationPatch(patch);
    }

    public String getBrandName(){return brandName;}
    public String getLogoUrl(){return logoUrl;}
    public String getFaviconUrl(){return faviconUrl;}
    public String getSeoTitle(){return seoTitle;}
    public String getSeoDescription(){return seoDescription;}
    public String getSeoKeywords(){return seoKeywords;}
    public String getSocialImageUrl(){return socialImageUrl;}
    public String getFooterSignature(){return footerSignature;}
    public String getHeroActionLabel(){return heroActionLabel;}
    public String getProductActionLabel(){return productActionLabel;}
    public String getCompanyActionLabel(){return companyActionLabel;}
    public String getJournalActionLabel(){return journalActionLabel;}
    public String getContactActionLabel(){return contactActionLabel;}
    public String getNewsHeading(){return newsHeading;}
    public String getNewsIntro(){return newsIntro;}
    public String getProductsEmptyTitle(){return productsEmptyTitle;}
    public String getJournalEmptyTitle(){return journalEmptyTitle;}
    public String getJournalEmptyDescription(){return journalEmptyDescription;}
    public String getFooterProductsHeading(){return footerProductsHeading;}
    public String getFooterLinksHeading(){return footerLinksHeading;}
    public String getFooterContactHeading(){return footerContactHeading;}
    public String getFooterAllProductsLabel(){return footerAllProductsLabel;}
    public String getNavigationJson(){return navigationJson;}
    public String getFooterLinksJson(){return footerLinksJson;}

    private static String normalizeMarkdownTheme(String value) {
        if (value == null || value.trim().isEmpty() || "classic".equals(value)) return "classic";
        if ("compact".equals(value) || "editorial".equals(value)) return value;
        throw new com.lianpayhub.common.error.BusinessException(com.lianpayhub.common.error.ErrorCode.BAD_REQUEST, "Markdown 主题仅支持 classic、compact、editorial");
    }

    public Long getId(){return id;} public String getName(){return name;} public String getEnglishName(){return englishName;}
    public String getHeroEyebrow(){return heroEyebrow;} public String getHeroTitle(){return heroTitle;}
    public String getHeroAccentTitle(){return heroAccentTitle;} public String getHeroDescription(){return heroDescription;}
    public String getProductsHeading(){return productsHeading;} public String getProductsIntro(){return productsIntro;}
    public String getSystemHeading(){return systemHeading;} public String getSystemIntro(){return systemIntro;}
    public String getJournalHeading(){return journalHeading;} public String getCompanyHeading(){return companyHeading;}
    public String getCompanyDescription(){return companyDescription;} public String getContactHeading(){return contactHeading;}
    public String getContactDescription(){return contactDescription;} public String getEmail(){return email;}
    public String getProductCountLabel(){return productCountLabel;} public String getYearsLabel(){return yearsLabel;}
    public String getFeaturedProductSlug(){return featuredProductSlug;}
    public String getHeroCarouselJson(){return heroCarouselJson;}
    public void setHeroCarouselJson(String value){this.heroCarouselJson=value;}
    public String getCompanyPrinciplesJson(){return companyPrinciplesJson;}
    public void setCompanyPrinciplesJson(String value){this.companyPrinciplesJson=value;}
    public String getHeroLocation(){return heroLocation;} public String getProductCountDescription(){return productCountDescription;}
    public String getYearsDescription(){return yearsDescription;} public String getSystemCtaLabel(){return systemCtaLabel;}
    public String getSystemCoreEyebrow(){return systemCoreEyebrow;} public String getSystemCoreTitle(){return systemCoreTitle;}
    public String getSystemCoreMeta(){return systemCoreMeta;} public String getSystemNodeOneTitle(){return systemNodeOneTitle;}
    public String getSystemNodeOneMeta(){return systemNodeOneMeta;} public String getSystemNodeTwoTitle(){return systemNodeTwoTitle;}
    public String getSystemNodeTwoMeta(){return systemNodeTwoMeta;} public String getSystemNodeThreeTitle(){return systemNodeThreeTitle;}
    public String getSystemNodeThreeMeta(){return systemNodeThreeMeta;} public String getPrincipleOneTitle(){return principleOneTitle;}
    public String getPrincipleOneDescription(){return principleOneDescription;} public String getPrincipleTwoTitle(){return principleTwoTitle;}
    public String getPrincipleTwoDescription(){return principleTwoDescription;} public String getPrincipleThreeTitle(){return principleThreeTitle;}
    public String getPrincipleThreeDescription(){return principleThreeDescription;} public String getContactEyebrow(){return contactEyebrow;}
    public String getFooterCopyright(){return footerCopyright;} public String getIcpNumber(){return icpNumber;}
    public String getThemeKey(){return themeKey;}
    public String getMarkdownTheme(){return markdownTheme;}
    public void setMarkdownTheme(String value){this.markdownTheme=normalizeMarkdownTheme(value);}
}

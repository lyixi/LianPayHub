package com.lianpayhub.service.website;

import com.lianpayhub.common.error.*;
import com.lianpayhub.repository.WebsiteMediaRepository;
import com.lianpayhub.domain.website.WebsiteSiteSettings;
import com.lianpayhub.domain.website.WebsiteRedirect;
import java.util.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class WebsiteMcpExtraService {
    private final WebsiteContentService content;
    private final WebsiteMediaUsageService usage;
    private final WebsiteMediaRepository media;
    private final WebsiteMcpReleaseService releases;
    private final WebsiteMcpGuardService guard;
    private final JdbcTemplate jdbc;
    private final WebsiteRedirectService redirects;
    public WebsiteMcpExtraService(WebsiteContentService content,WebsiteMediaUsageService usage,WebsiteMediaRepository media,WebsiteMcpReleaseService releases,WebsiteMcpGuardService guard,JdbcTemplate jdbc,WebsiteRedirectService redirects){this.content=content;this.usage=usage;this.media=media;this.releases=releases;this.guard=guard;this.jdbc=jdbc;this.redirects=redirects;}
    public static String permission(String name){switch(name){case "media_formats":case "key_read":case "operations_get":return "";case "leads_list":case "leads_get":return "leads.read";case "leads_update":return "leads.update";case "media_get":case "media_references":return "media.read";case "releases_list":case "releases_get":return "releases.read";case "releases_create":return "releases.create";case "releases_activate":case "releases_deactivate":return "releases.activate";case "releases_delete":return "releases.delete";case "audit_list":return "audit.read";case "redirects_list":case "redirects_get":return "redirects.read";case "redirects_create":return "redirects.create";case "redirects_update":return "redirects.update";case "redirects_delete":return "redirects.delete";default:return null;}}
    public List<Map<String,Object>> tools(WebsiteAutomationKeyService.Key key){
        List<Map<String,Object>> result=new ArrayList<Map<String,Object>>();
        add(result,key,"media_formats","Discover supported download, image and video extensions; use before uploading installers or creating releases",m(),Collections.emptyList());
        add(result,key,"key_read","Read this Key's permissions and product scope",m(),Collections.emptyList());
        add(result,key,"operations_get","Look up the durable success result of this Key's idempotencyKey; NOT_FOUND means no committed success was found",m("operationKey",s("Idempotency key of the write")),Arrays.asList("operationKey"));
        add(result,key,"leads_list","List consultation leads with pagination",page(),Collections.emptyList());
        add(result,key,"leads_get","Read a consultation lead",m("id",integer()),Arrays.asList("id"));
        add(result,key,"leads_update","Change consultation status",m("id",integer(),"status",m("type","string","enum",Arrays.asList("NEW","PROCESSING","CLOSED"))),Arrays.asList("id","status"));
        add(result,key,"media_get","Read media metadata and SHA-256",m("id",integer()),Arrays.asList("id"));
        add(result,key,"media_references","List content and release records using this media; referenced media cannot be deleted",m("id",integer()),Arrays.asList("id"));
        add(result,key,"releases_list","List a product's release history with pagination",merge(page(),m("slug",s("Product slug"))),Arrays.asList("slug"));
        add(result,key,"releases_get","Read one product release",m("slug",s("Product slug"),"id",integer()),Arrays.asList("slug","id"));
        add(result,key,"releases_create","Record a verified uploaded package without changing download links",m("slug",s("Product slug"),"channel",s("Channel, e.g. windows-x64 or android"),"version",s("Release version"),"mediaId",integer(),"sha256",s("Expected SHA-256 returned by upload")),Arrays.asList("slug","channel","version","mediaId","sha256"));
        add(result,key,"releases_activate","Atomically switch one channel to this recorded release, or roll back to an earlier release. Requires products.update and, for published products, products.publish. expectedRevision is the PRODUCT revision",m("slug",s("Product slug"),"id",integer()),Arrays.asList("slug","id"));
        add(result,key,"releases_deactivate","Withdraw this channel from product downloads. Requires products.update and, for published products, products.publish. expectedRevision is the PRODUCT revision",m("slug",s("Product slug"),"id",integer()),Arrays.asList("slug","id"));
        add(result,key,"releases_delete","Delete an inactive release record; the file is retained. Remove references before deleting the file",m("slug",s("Product slug"),"id",integer()),Arrays.asList("slug","id"));
        add(result,key,"audit_list","List only this Key's calls; filter by runId or failuresOnly",merge(page(),m("runId",s("Run identifier"),"failuresOnly",m("type","boolean"))),Collections.emptyList());
        if (key.productSlugs.isEmpty()) {
            add(result,key,"redirects_list","List website redirect rules, newest first",page(),Collections.emptyList());
            add(result,key,"redirects_get","Read a redirect rule and its revision",m("id",integer()),Arrays.asList("id"));
            add(result,key,"redirects_create","Create a website redirect; use enabled=false to stage a rule for review",
                    redirectFields(),Arrays.asList("sourceUrl","targetUrl"));
            add(result,key,"redirects_update","Update or toggle a redirect rule; omitted fields are preserved",
                    merge(redirectFields(),m("id",integer())),Arrays.asList("id"));
            add(result,key,"redirects_delete","Delete a redirect rule",m("id",integer()),Arrays.asList("id"));
        }
        return result;
    }

    private Map<String,Object> redirectFields() {
        return m("sourceUrl",m("type","string","maxLength",2048,"description","Old HTTP(S) URL or site-relative path. If supplied, query parameters must match; order is ignored."),
                "targetUrl",m("type","string","maxLength",2048,"description","Destination HTTP(S) URL or site-relative path"),
                "statusCode",m("type","integer","enum",Arrays.asList(301,302),"default",301),
                "enabled",m("type","boolean","default",true));
    }

    public Object call(WebsiteAutomationKeyService.Key key,HttpServletRequest request,String name,Map<String,Object> args){
        String slug=(String)args.get("slug");long id=args.containsKey("id")?((Number)args.get("id")).longValue():0;
        switch(name){
            case "media_formats":return WebsiteMediaService.formats();
            case "key_read":return m("name",key.name,"permissions",key.permissions,"productSlugs",key.productSlugs);
            case "operations_get":return guard.operation(key.id,(String)args.get("operationKey"));
            case "leads_list":return slice(content.adminLeads(),args);
            case "leads_get":return content.adminLeads().stream().filter(l->l.getId()==id).findFirst().orElseThrow(()->new BusinessException(ErrorCode.NOT_FOUND,"线索不存在"));
            case "leads_update":return content.leadStatus(id,(String)args.get("status"));
            case "media_get":return media.findById(id).orElseThrow(()->new BusinessException(ErrorCode.NOT_FOUND,"媒体不存在"));
            case "media_references":return usage.references(id);
            case "releases_list":return releases.list(slug,pageNumber(args),pageSize(args));
            case "releases_get":return releases.get(slug,id);
            case "releases_create":return releases.create(key,slug,(String)args.get("channel"),(String)args.get("version"),((Number)args.get("mediaId")).longValue(),(String)args.get("sha256"),(String)request.getAttribute("mcpSourceRevision"),(String)request.getAttribute("mcpChangeReason"));
            case "releases_activate":return releases.activate(key,request,slug,id);
            case "releases_deactivate":return releases.deactivate(key,request,slug,id);
            case "releases_delete":return releases.delete(slug,id);
            case "redirects_list":return redirects.list(pageNumber(args),pageSize(args));
            case "redirects_get":return redirects.get(id);
            case "redirects_create":return saveRedirect(null,args);
            case "redirects_update":return saveRedirect(id,args);
            case "redirects_delete":redirects.delete(id);return m("deleted",true,"id",id);
            case "audit_list":return jdbc.queryForList("SELECT * FROM website_automation_call WHERE key_id=? AND (? IS NULL OR run_id=?) AND (?=0 OR status_code>=400) ORDER BY id DESC LIMIT ? OFFSET ?",key.id,args.get("runId"),args.get("runId"),Boolean.TRUE.equals(args.get("failuresOnly"))?1:0,pageSize(args),pageNumber(args)*pageSize(args));
            default:throw new BusinessException(ErrorCode.NOT_FOUND,"工具不存在");
        }
    }
    private WebsiteRedirect saveRedirect(Long id, Map<String,Object> args) {
        WebsiteRedirect old = id == null ? null : redirects.get(id);
        String source = (String) args.getOrDefault("sourceUrl", old == null ? null : old.getSourceUrl());
        String target = (String) args.getOrDefault("targetUrl", old == null ? null : old.getTargetUrl());
        Number status = (Number) args.getOrDefault("statusCode", old == null ? null : old.getStatusCode());
        Boolean enabled = (Boolean) args.getOrDefault("enabled", old == null ? null : old.isEnabled());
        return redirects.save(id, source, target, status == null ? null : status.intValue(), enabled);
    }

    public static int pageNumber(Map<String,Object> a){return a.containsKey("page")?((Number)a.get("page")).intValue():0;}
    public void requireIconScope(WebsiteAutomationKeyService.Key key,String url){
        if(key.productSlugs.isEmpty()||url==null||url.trim().isEmpty())return;
        com.lianpayhub.domain.website.WebsiteMedia item=media.findAllByOrderByCreatedAtDesc().stream().filter(asset->url.trim().equals(asset.getUrl())).findFirst().orElseThrow(()->new BusinessException(ErrorCode.BAD_REQUEST,"产品图标请选择已上传的图片资源"));
        requireMediaScope(key,item.getId());
    }
    public void requireMediaScope(WebsiteAutomationKeyService.Key key,long id){if(key.productSlugs.isEmpty())return;com.lianpayhub.domain.website.WebsiteMedia item=media.findById(id).orElseThrow(()->new BusinessException(ErrorCode.NOT_FOUND,"媒体不存在"));if(!key.productSlugs.contains(item.getProductSlug()))throw new BusinessException(ErrorCode.FORBIDDEN,"媒体不在当前 Key 的产品范围内");}
    public static int pageSize(Map<String,Object> a){return a.containsKey("size")?((Number)a.get("size")).intValue():20;}
    public static <T> List<T> slice(List<T> source,Map<String,Object> args){int from=Math.min(source.size(),pageNumber(args)*pageSize(args));return source.subList(from,Math.min(source.size(),from+pageSize(args)));}
    public static Map<String,Object> page(){return m("page",m("type","integer","minimum",0,"maximum",10000),"size",m("type","integer","minimum",1,"maximum",100));}
    public static Map<String,Object> siteProperties(){Map<String,Object> p=new LinkedHashMap<String,Object>();for(java.lang.reflect.Field f:WebsiteSiteSettings.class.getDeclaredFields())if(f.getType()==String.class){Map<String,Object> property=s(siteFieldDescription(f.getName()));jakarta.persistence.Column column=f.getAnnotation(jakarta.persistence.Column.class);if(column!=null&&column.columnDefinition().isEmpty())property.put("maxLength",column.length());p.put(f.getName(),property);};return p;}
    private static String siteFieldDescription(String name) {
        if("navigationJson".equals(name)||"footerLinksJson".equals(name))return "Ordered JSON string array of {label,url}, max 20 items. Use site-relative or HTTP(S) URLs; [] clears navigation.";
        if(java.util.Arrays.asList("logoUrl","faviconUrl","socialImageUrl").contains(name))return "Optional site image: upload media first, then use returned relative URL. Empty string removes it; referenced media is protected from deletion.";
        if("brandName".equals(name))return "Short brand name used in header, homepage and footer. Empty uses company name.";
        if("seoTitle".equals(name))return "Homepage search title; empty uses company name.";
        return "Site field "+name+"; omit to preserve, empty string hides optional copy.";
    }
    private void add(List<Map<String,Object>> list,WebsiteAutomationKeyService.Key key,String name,String description,Map<String,Object> fields,List<String> required){String p=permission(name);if(!p.isEmpty()&&!key.permissions.contains(p))return;list.add(m("name",name,"description",description,"inputSchema",m("type","object","properties",fields,"required",new ArrayList<String>(required),"additionalProperties",false)));}
    public static Map<String,Object> s(String desc){return m("type","string","description",desc);}
    private static Map<String,Object> integer(){return m("type","integer","minimum",1);}
    private static Map<String,Object> merge(Map<String,Object> a,Map<String,Object> b){a.putAll(b);return a;}
    public static Map<String,Object> m(Object... pairs){Map<String,Object> r=new LinkedHashMap<String,Object>();for(int i=0;i<pairs.length;i+=2)r.put((String)pairs[i],pairs[i+1]);return r;}
}

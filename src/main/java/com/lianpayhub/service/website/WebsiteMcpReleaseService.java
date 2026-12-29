package com.lianpayhub.service.website;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.*;
import com.lianpayhub.domain.website.*;
import com.lianpayhub.repository.WebsiteMediaRepository;
import com.lianpayhub.web.api.WebsiteAutomationController;
import java.util.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import java.sql.Statement;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WebsiteMcpReleaseService {
    private final JdbcTemplate jdbc;
    private final WebsiteMediaRepository media;
    private final ObjectMapper mapper;
    private final WebsiteAutomationController operations;
    private final WebsiteAutomationKeyService keys;
    public WebsiteMcpReleaseService(JdbcTemplate jdbc,WebsiteMediaRepository media,ObjectMapper mapper,WebsiteAutomationController operations,WebsiteAutomationKeyService keys){this.jdbc=jdbc;this.media=media;this.mapper=mapper;this.operations=operations;this.keys=keys;}

    public List<Map<String,Object>> list(String slug,int page,int size){return jdbc.queryForList("SELECT * FROM website_product_release WHERE product_slug=? ORDER BY id DESC LIMIT ? OFFSET ?",slug,size,page*size);}
    public Map<String,Object> get(String slug,long id){List<Map<String,Object>> rows=jdbc.queryForList("SELECT * FROM website_product_release WHERE id=? AND product_slug=?",id,slug);if(rows.isEmpty())throw new BusinessException(ErrorCode.NOT_FOUND,"发布记录不存在");return rows.get(0);}

    @Transactional
    public Map<String,Object> create(WebsiteAutomationKeyService.Key key,String slug,String channel,String version,long mediaId,String sha256,String source,String reason){
        if(slug==null||!slug.matches("[a-z0-9]+(?:-[a-z0-9]+)*")||channel==null||!channel.matches("[a-z0-9_-]{1,64}")||version==null||!version.matches("[A-Za-z0-9_.+-]{1,80}"))throw bad("slug、channel 或 version 格式无效");
        operations.product(slug);
        WebsiteMedia file=media.findById(mediaId).orElseThrow(()->new BusinessException(ErrorCode.NOT_FOUND,"媒体不存在"));
        if(!key.productSlugs.isEmpty()&&!slug.equals(file.getProductSlug()))throw new BusinessException(ErrorCode.FORBIDDEN,"限定产品的 Key 只能使用上传至该产品的文件");
        com.lianpayhub.service.storage.AllowedFileType type=com.lianpayhub.service.storage.AllowedFileType.forFilename(file.getFileName());
        if(type==null||type.getCategory()!=com.lianpayhub.service.storage.FileCategory.DOWNLOAD)throw bad("发布记录需要安装包或下载文件");
        if(file.getSha256()==null||!file.getSha256().equalsIgnoreCase(sha256))throw bad("SHA-256 不匹配，旧文件需重新上传后发布");
        if(!jdbc.queryForList("SELECT id FROM website_product_release WHERE product_slug=? AND channel=? AND version=?",slug,channel,version).isEmpty())throw new BusinessException(ErrorCode.CONFLICT,"该渠道版本已存在");
        KeyHolder holder=new GeneratedKeyHolder();
        jdbc.update(connection->{java.sql.PreparedStatement ps=connection.prepareStatement("INSERT INTO website_product_release (product_slug,channel,version,media_id,file_name,url,sha256,size_bytes,active,source_revision,change_reason,key_id,created_at) VALUES (?,?,?,?,?,?,?,?,b'0',?,?,?,NOW())",Statement.RETURN_GENERATED_KEYS);Object[] values={slug,channel,version,mediaId,file.getFileName(),file.getUrl(),file.getSha256(),file.getSizeBytes(),source,reason,key.id};for(int i=0;i<values.length;i++)ps.setObject(i+1,values[i]);return ps;},holder);
        return get(slug,holder.getKey().longValue());
    }

    @Transactional
    public Map<String,Object> activate(WebsiteAutomationKeyService.Key key,HttpServletRequest request,String slug,long id){
        Map<String,Object> release=get(slug,id);
        Map<String,Object> product=operations.product(slug).getData();
        keys.require(key,"products.update",slug);
        if("PUBLISHED".equals(String.valueOf(product.get("status"))))keys.require(key,"products.publish",slug);
        WebsiteMedia file=media.findById(((Number)release.get("media_id")).longValue()).orElseThrow(()->new BusinessException(ErrorCode.NOT_FOUND,"发布文件已不存在"));
        if(!Objects.equals(file.getSha256(),release.get("sha256")))throw bad("发布文件校验值已变化");
        List<Map<String,Object>> files=new ArrayList<Map<String,Object>>();
        try{Object original=product.get("downloadJson");if(original!=null&&!original.toString().trim().isEmpty())files=mapper.readValue(original.toString(),new TypeReference<List<Map<String,Object>>>(){});}catch(Exception ex){throw bad("当前下载文件列表无效，请先修正 downloadJson");}
        String channel=String.valueOf(release.get("channel"));
        int index=-1;for(int i=0;i<files.size();i++)if(channel.equals(files.get(i).get("channel"))){index=i;break;}
        Map<String,Object> entry=new LinkedHashMap<String,Object>();entry.put("id",file.getId());entry.put("url",file.getUrl());entry.put("title",channel+" "+release.get("version"));entry.put("channel",channel);entry.put("version",release.get("version"));entry.put("fileName",file.getFileName());entry.put("contentType",file.getContentType());entry.put("sizeBytes",file.getSizeBytes());entry.put("sha256",file.getSha256());
        if(index<0)files.add(entry);else files.set(index,entry);
        for(int i=0;i<files.size();i++)files.get(i).put("sortOrder",i);
        Map<String,Object> patch=new LinkedHashMap<String,Object>();
        try{patch.put("downloadJson",mapper.writeValueAsString(files));}catch(Exception ex){throw new IllegalStateException(ex);}
        patch.put("downloadUrl",files.get(0).get("url"));
        List<ProductAction> actions=mapper.convertValue(product.get("actions"),new TypeReference<List<ProductAction>>(){});
        ProductAction button=null;
        for(ProductAction action:actions)if(channel.equals(action.channel)){button=action;break;}
        if(button==null)for(ProductAction action:actions)if(("DOWNLOAD".equals(action.type)||"下载安装包".equals(action.label))&&(action.url==null||action.url.trim().isEmpty())&&action.channel==null){button=action;break;}
        if(button==null){button=new ProductAction("下载安装包 · "+channel,"","DOWNLOAD",channel);actions.add(button);}
        button.url=file.getUrl();button.channel=channel;button.type="DOWNLOAD";
        patch.put("actions",actions);
        Map<String,Object> updated=operations.updateProduct(request,slug,patch).getData();
        jdbc.update("UPDATE website_product_release SET active=b'0' WHERE product_slug=? AND channel=?",slug,channel);
        jdbc.update("UPDATE website_product_release SET active=b'1' WHERE id=?",id);
        updated.put("release",get(slug,id));return updated;
    }

    @Transactional
    public Map<String,Object> deactivate(WebsiteAutomationKeyService.Key key,HttpServletRequest request,String slug,long id){
        Map<String,Object> release=get(slug,id);Map<String,Object> product=operations.product(slug).getData();
        keys.require(key,"products.update",slug);if("PUBLISHED".equals(String.valueOf(product.get("status"))))keys.require(key,"products.publish",slug);
        List<Map<String,Object>> files;
        try{String original=(String)product.get("downloadJson");files=original==null||original.trim().isEmpty()?new ArrayList<Map<String,Object>>():mapper.readValue(original,new TypeReference<List<Map<String,Object>>>(){});}catch(Exception ex){throw bad("下载列表格式无效");}
        files.removeIf(file->Objects.equals(file.get("channel"),release.get("channel")));
        Map<String,Object> patch=new LinkedHashMap<String,Object>();try{patch.put("downloadJson",mapper.writeValueAsString(files));}catch(Exception ex){throw new IllegalStateException(ex);}
        patch.put("downloadUrl",files.isEmpty()?"":files.get(0).get("url"));
        List<ProductAction> actions=mapper.convertValue(product.get("actions"),new TypeReference<List<ProductAction>>(){});
        for(ProductAction action:actions)if(Objects.equals(action.channel,release.get("channel")))action.url="";
        patch.put("actions",actions);
        Map<String,Object> updated=operations.updateProduct(request,slug,patch).getData();
        jdbc.update("UPDATE website_product_release SET active=b'0' WHERE product_slug=? AND channel=?",slug,release.get("channel"));return updated;
    }
    @Transactional
    public Map<String,Object> delete(String slug,long id){Map<String,Object> row=get(slug,id);Object active=row.get("active");if(Boolean.TRUE.equals(active)||(active instanceof Number&&((Number)active).intValue()!=0)||(active instanceof byte[]&&((byte[])active)[0]!=0))throw new BusinessException(ErrorCode.CONFLICT,"不能删除当前启用的发布记录");jdbc.update("DELETE FROM website_product_release WHERE id=?",id);return Collections.singletonMap("deleted",true);}
    private BusinessException bad(String s){return new BusinessException(ErrorCode.BAD_REQUEST,s);}
}

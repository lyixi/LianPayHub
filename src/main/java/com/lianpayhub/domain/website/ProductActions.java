package com.lianpayhub.domain.website;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.*;
import java.net.URI;
import java.util.*;

public final class ProductActions {
    private static final ObjectMapper JSON=new ObjectMapper();
    private ProductActions(){}
    public static List<ProductAction> read(String json,String downloads,String download,String purchase){
        if(json!=null){try{return identify(JSON.readValue(json,new TypeReference<List<ProductAction>>(){}));}catch(Exception ex){return Collections.emptyList();}}
        List<ProductAction> actions=new ArrayList<ProductAction>();
        if(downloads!=null&&!downloads.trim().isEmpty())try{
            List<Map<String,Object>> files=JSON.readValue(downloads,new TypeReference<List<Map<String,Object>>>(){});
            for(Map<String,Object> file:files){String url=text(file.get("url"));if(!safeUrl(url))continue;
                boolean installer=file.get("fileName")!=null||isFile(url);String title=text(file.get("title"));
                actions.add(new ProductAction(title.isEmpty()?(installer?"下载安装包":"前往官网"):title,url,installer?"DOWNLOAD":"LINK",file.get("channel")==null?null:text(file.get("channel"))));}
        }catch(Exception ignored){}
        if(safeUrl(download)&&actions.stream().noneMatch(a->download.equals(a.url)))actions.add(new ProductAction(isFile(download)?"下载安装包":"前往官网",download,isFile(download)?"DOWNLOAD":"LINK",null));
        if(safeUrl(purchase)&&actions.stream().noneMatch(a->purchase.equals(a.url)))actions.add(new ProductAction("前往官网",purchase,"LINK",null));
        return identify(actions);
    }
    // Legacy buttons have no stored id. Use a repeatable id until the next save.
    private static List<ProductAction> identify(List<ProductAction> actions){
        Map<String,Integer> occurrences=new HashMap<>();
        for(ProductAction a:actions){
            if(a.actionId!=null)continue;
            String identity=Arrays.asList(a.type,a.label,a.url,a.channel).toString();
            String seed=identity+"#"+occurrences.merge(identity,1,Integer::sum);
            a.actionId=UUID.nameUUIDFromBytes(seed.getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
        }
        return actions;
    }
    public static String encode(List<ProductAction> input){
        if(input==null||input.size()>20)throw bad("按钮列表最多 20 项");
        List<ProductAction> normalized=new ArrayList<ProductAction>();
        Set<String> ids=new HashSet<>();
        for(ProductAction a:input){
            if(a==null)throw bad("按钮不能为空");
            String label=text(a.label),url=text(a.url),type=a.type==null?"LINK":a.type;
            if(label.isEmpty()||label.length()>80)throw bad("按钮文字必填，最长 80 字符");
            if(!Arrays.asList("DOWNLOAD","LINK").contains(type))throw bad("按钮类型只支持 DOWNLOAD 或 LINK");
            if(url.length()>2048||!url.isEmpty()&&!safeUrl(url))throw bad("按钮链接仅支持 HTTP(S) 地址或站内相对路径");
            if(a.channel!=null&&!a.channel.matches("[a-z0-9_-]{1,64}"))throw bad("按钮渠道格式无效");
            ProductAction button=new ProductAction(label,url,type,a.channel);
            button.actionId=a.actionId==null?UUID.randomUUID().toString():a.actionId;
            if(!button.actionId.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")||!ids.add(button.actionId))
                throw bad("按钮标识无效或重复");
            normalized.add(button);
        }
        try{String json=JSON.writeValueAsString(normalized);if(json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>60000)throw bad("按钮列表内容过长");return json;}catch(Exception ex){throw bad("按钮列表格式无效");}
    }
    public static boolean safeUrl(String url){
        if(url==null||url.trim().isEmpty()||url.contains("\\")||url.chars().anyMatch(c->c<32||c==127))return false;
        try{URI uri=new URI(url);if(url.startsWith("/"))return !url.startsWith("//")&&uri.getRawAuthority()==null;
            return ("https".equalsIgnoreCase(uri.getScheme())||"http".equalsIgnoreCase(uri.getScheme()))&&uri.getHost()!=null&&uri.getUserInfo()==null;
        }catch(Exception ex){return false;}
    }
    private static boolean isFile(String url){try{com.lianpayhub.service.storage.AllowedFileType type=com.lianpayhub.service.storage.AllowedFileType.forFilename(new URI(url).getPath());return type!=null&&type.getCategory()==com.lianpayhub.service.storage.FileCategory.DOWNLOAD;}catch(Exception ex){return false;}}
    private static String text(Object v){return v==null?"":String.valueOf(v).trim();}
    private static BusinessException bad(String message){return new BusinessException(ErrorCode.BAD_REQUEST,message);}
}

package com.lianpayhub.service.website;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.Supplier;
import jakarta.persistence.EntityManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** The operation and its replay result commit in the same database transaction. */
@Service
public class WebsiteMcpGuardService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final EntityManager entities;
    private final TransactionTemplate transaction;

    public WebsiteMcpGuardService(JdbcTemplate jdbc, ObjectMapper mapper, EntityManager entities, PlatformTransactionManager manager) {
        this.jdbc=jdbc; this.mapper=mapper.copy().configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS,true);
        this.entities=entities; this.transaction=new TransactionTemplate(manager);
    }

    public static boolean writes(String name) {
        return !(name.endsWith("_list") || name.endsWith("_get") || name.endsWith("_read") || name.equals("media_formats") || name.equals("media_references") || name.equals("media_upload_status") || name.equals("operations_get"));
    }

    public Object execute(long keyId, String name, Map<String,Object> args, String idem, Supplier<Object> action, Runnable replayed) {
        if (!writes(name)) return transaction.execute(status->{jdbc.queryForObject("SELECT id FROM website_mcp_write_lock WHERE id=1 FOR UPDATE",Integer.class);return decorate(name,action.get());});
        if (idem==null || !idem.matches("[A-Za-z0-9_.:-]{1,128}")) throw bad("写操作必须提供 idempotencyKey，长度 1–128，仅限字母、数字及 _ . : -");
        String hash=digest(name+"\n"+encode(args));
        return transaction.execute(status -> {
            jdbc.queryForObject("SELECT id FROM website_mcp_write_lock WHERE id=1 FOR UPDATE",Integer.class);
            List<Map<String,Object>> old=jdbc.queryForList("SELECT request_hash,response_json FROM website_mcp_idempotency WHERE key_id=? AND idempotency_key=?",keyId,idem);
            if (!old.isEmpty()) {
                if (!hash.equals(old.get(0).get("request_hash"))) throw conflict("同一幂等键已用于不同工具或参数");
                replayed.run(); return decode((String)old.get(0).get("response_json"));
            }
            String table=table(name);
            boolean target=table!=null && !(name.endsWith("_create") || name.endsWith("_list") || name.equals("media_upload") || name.equals("media_upload_finish"));
            if (target) {
                Object identity=identity(name,args);
                String column=column(name);
                List<Map<String,Object>> rows=jdbc.queryForList("SELECT * FROM "+table+" WHERE "+column+"=? FOR UPDATE",identity);
                if (rows.isEmpty()) throw new BusinessException(ErrorCode.NOT_FOUND,"资源不存在");
                Object expected=args.get("expectedRevision");
                if (!(expected instanceof String)) throw bad("修改资源必须提供读取结果中的 expectedRevision");
                if (!digest(encode(rows.get(0))).equals(expected)) throw conflict("资源已被修改，请重新读取后提交");
            }
            Object result=action.get();
            entities.flush();
            Object decorated=decorate(name,result);
            jdbc.update("INSERT INTO website_mcp_idempotency (key_id,idempotency_key,request_hash,response_json,created_at) VALUES (?,?,?,?,NOW())",keyId,idem,hash,encode(decorated));
            return decorated;
        });
    }

    @SuppressWarnings("unchecked")
    public Object decorate(String name,Object data) {
        if (data==null) return null;
        if (data instanceof Collection) {
            List<Object> result=new ArrayList<Object>();
            for(Object item:(Collection<?>)data) result.add(decorate(name,item));
            return result;
        }
        if (table(name)==null) return data;
        Map<String,Object> result=mapper.convertValue(data,Map.class);
        Object identity="slug".equals(column(name))?result.get("slug"):result.get("id");
        if(identity!=null) {
            List<Map<String,Object>> rows=jdbc.queryForList("SELECT * FROM "+table(name)+" WHERE "+column(name)+"=?",identity);
            if(!rows.isEmpty()) result.put("revision",digest(encode(rows.get(0))));
        }
        return result;
    }
    public Map<String,Object> operation(long keyId,String idem) {
        List<Map<String,Object>> rows=jdbc.queryForList("SELECT response_json,created_at FROM website_mcp_idempotency WHERE key_id=? AND idempotency_key=?",keyId,idem);
        Map<String,Object> result=new LinkedHashMap<String,Object>(); result.put("idempotencyKey",idem);
        result.put("state",rows.isEmpty()?"NOT_FOUND":"SUCCEEDED");
        if(!rows.isEmpty()){result.put("result",decode((String)rows.get(0).get("response_json")));result.put("createdAt",rows.get(0).get("created_at"));}
        return result;
    }
    private String table(String name) {
        if(name.equals("media_upload_finish"))return "website_media";
        if(name.equals("releases_activate")||name.equals("releases_deactivate"))return "website_product";
        if(name.startsWith("releases_"))return "website_product_release";
        if(name.startsWith("products_"))return "website_product";
        if(name.startsWith("articles_"))return "website_article";
        if(name.startsWith("pages_"))return "website_page";
        if(name.startsWith("leads_"))return "website_lead";
        if(name.equals("media_get")||name.equals("media_list")||name.equals("media_update")||name.equals("media_delete")||name.equals("media_upload"))return "website_media";
        if(name.startsWith("site_"))return "website_site_settings";
        if(name.startsWith("redirects_"))return "website_redirect";
        return null;
    }
    private String column(String name){return name.equals("releases_activate")||name.equals("releases_deactivate")||name.startsWith("products_")||name.startsWith("articles_")||name.startsWith("pages_")?"slug":"id";}
    private Object identity(String name,Map<String,Object> args){return name.startsWith("site_")?1:args.get(column(name));}
    public String encode(Object value){try{return mapper.writeValueAsString(value);}catch(Exception ex){throw new IllegalArgumentException("Cannot encode operation",ex);}}
    private Object decode(String value){try{return mapper.readValue(value,Object.class);}catch(Exception ex){throw new IllegalStateException("Invalid stored result",ex);}}
    public static String digest(String value){try{byte[] bytes=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));StringBuilder s=new StringBuilder();for(byte b:bytes)s.append(String.format("%02x",b&255));return s.toString();}catch(Exception ex){throw new IllegalStateException(ex);}}
    private BusinessException conflict(String message){return new BusinessException(ErrorCode.CONFLICT,message);}
    private BusinessException bad(String message){return new BusinessException(ErrorCode.BAD_REQUEST,message);}
}

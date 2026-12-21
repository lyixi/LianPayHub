package com.lianpayhub.service.website;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class WebsiteAutomationKeyService {
    public static final List<String> PERMISSIONS = Collections.unmodifiableList(Arrays.asList(
            "products.read", "products.create", "products.update", "products.delete", "products.publish",
            "articles.read", "articles.create", "articles.update", "articles.delete", "articles.publish",
            "pages.read", "pages.create", "pages.update", "pages.delete", "pages.publish",
            "media.read", "media.upload", "media.update", "media.delete", "site.read", "site.update",
            "redirects.read", "redirects.create", "redirects.update", "redirects.delete",
            "leads.read", "leads.update", "releases.read", "releases.create", "releases.activate", "releases.delete", "audit.read"));
    private static final SecureRandom RANDOM = new SecureRandom();
    private final JdbcTemplate jdbc;

    public WebsiteAutomationKeyService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Map<String, Object> create(String name, Collection<String> requested, Collection<String> productSlugs, LocalDateTime expiresAt) {
        if (name == null || name.trim().isEmpty() || name.length() > 100 || requested == null || requested.isEmpty())
            throw new BusinessException(ErrorCode.BAD_REQUEST, "名称和权限不能为空");
        Set<String> permissions = new LinkedHashSet<String>(requested);
        if (!PERMISSIONS.containsAll(permissions)) throw new BusinessException(ErrorCode.BAD_REQUEST, "包含不支持的权限");
        Set<String> scopes = productSlugs == null ? new LinkedHashSet<String>() : new LinkedHashSet<String>(productSlugs);
        for (String slug : scopes) if (slug == null || !slug.matches("[a-z0-9]+(?:-[a-z0-9]+)*") || slug.length() > 80)
            throw new BusinessException(ErrorCode.BAD_REQUEST, "产品范围格式不正确");
        if (!scopes.isEmpty()) {
            if (permissions.stream().anyMatch(p -> !p.startsWith("products.") && !p.startsWith("releases.") && !p.startsWith("media.") && !"audit.read".equals(p)))
                throw new BusinessException(ErrorCode.BAD_REQUEST, "指定产品范围的 Key 只能授权产品和媒体接口");
        }
        if (expiresAt != null && !expiresAt.isAfter(LocalDateTime.now()))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "过期时间必须晚于当前时间");
        byte[] random = new byte[32]; RANDOM.nextBytes(random);
        String secret = "wsa_" + Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        String prefix = secret.substring(0, 16);
        LocalDateTime now = LocalDateTime.now();
        jdbc.update("INSERT INTO website_automation_key (name,key_prefix,secret_hash,permissions,product_slugs,expires_at,enabled,created_at,updated_at) VALUES (?,?,?,?,?,?,b'1',?,?)",
                name.trim(), prefix, hash(secret), String.join(",", permissions), scopes.isEmpty() ? null : String.join(",", scopes), expiresAt, now, now);
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("key", secret); result.put("keyInfo", jdbc.queryForMap("SELECT id,name,key_prefix,permissions,product_slugs,expires_at,enabled,created_at FROM website_automation_key WHERE key_prefix=?", prefix));
        return result;
    }

    public List<Map<String, Object>> list() {
        return jdbc.queryForList("SELECT id,name,key_prefix,permissions,product_slugs,expires_at,enabled,created_at FROM website_automation_key ORDER BY id DESC");
    }

    public void setEnabled(long id, boolean enabled) {
        if (jdbc.update("UPDATE website_automation_key SET enabled=?,updated_at=NOW() WHERE id=?", enabled, id) == 0)
            throw new BusinessException(ErrorCode.NOT_FOUND, "Key 不存在");
    }

    public void deleteDisabled(long id) {
        if (jdbc.update("DELETE FROM website_automation_key WHERE id=? AND enabled=b'0'", id) != 0) return;
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM website_automation_key WHERE id=?", Integer.class, id);
        if (count == null || count == 0) throw new BusinessException(ErrorCode.NOT_FOUND, "Key 不存在");
        throw new BusinessException(ErrorCode.BAD_REQUEST, "请先禁用 Key 再删除");
    }

    public Key authenticate(String secret) {
        if (secret == null || !secret.matches("wsa_[A-Za-z0-9_-]{43}")) throw new BusinessException(ErrorCode.SESSION_EXPIRED, "API Key 无效");
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT id,name,secret_hash,permissions,product_slugs,expires_at,enabled FROM website_automation_key WHERE key_prefix=?", secret.substring(0, 16));
        if (rows.isEmpty() || !MessageDigest.isEqual(hash(secret).getBytes(StandardCharsets.US_ASCII), String.valueOf(rows.get(0).get("secret_hash")).getBytes(StandardCharsets.US_ASCII)))
            throw new BusinessException(ErrorCode.SESSION_EXPIRED, "API Key 无效");
        Map<String, Object> row = rows.get(0);
        if (!enabled(row.get("enabled"))) throw new BusinessException(ErrorCode.SESSION_EXPIRED, "API Key 已禁用");
        if (row.get("expires_at") != null && !((java.sql.Timestamp) row.get("expires_at")).toLocalDateTime().isAfter(LocalDateTime.now()))
            throw new BusinessException(ErrorCode.SESSION_EXPIRED, "API Key 已过期");
        String rawScopes = (String) row.get("product_slugs");
        Set<String> scopes = rawScopes == null || rawScopes.trim().isEmpty() ? Collections.<String>emptySet()
                : new LinkedHashSet<String>(Arrays.asList(rawScopes.split(",")));
        return new Key(((Number) row.get("id")).longValue(), String.valueOf(row.get("name")),
                new LinkedHashSet<String>(Arrays.asList(String.valueOf(row.get("permissions")).split(","))), scopes);
    }

    public void require(Key key, String permission, String productSlug) {
        if (!key.permissions.contains(permission)) throw new BusinessException(ErrorCode.FORBIDDEN, "API Key 未获得 " + permission + " 权限");
        if (!key.productSlugs.isEmpty() && permission.startsWith("redirects."))
            throw new BusinessException(ErrorCode.FORBIDDEN, "链接跳转需要站点级 API Key");
        if (!key.productSlugs.isEmpty() && productSlug != null && !key.productSlugs.contains(productSlug))
            throw new BusinessException(ErrorCode.FORBIDDEN, "API Key 无权操作该产品");
    }
    public void rateLimit(Key key){Integer calls=jdbc.queryForObject("SELECT COUNT(*) FROM website_automation_call WHERE key_id=? AND created_at>DATE_SUB(NOW(),INTERVAL 1 MINUTE)",Integer.class,key.id);if(calls!=null&&calls>=300)throw new BusinessException(ErrorCode.RATE_LIMITED,"当前 Key 每分钟最多调用 300 次，请稍后重试");}

    private boolean enabled(Object value) {
        if (value instanceof Boolean) return (Boolean) value;
        if (value instanceof byte[]) return ((byte[]) value).length > 0 && ((byte[]) value)[0] != 0;
        return value != null && ("1".equals(String.valueOf(value)) || "true".equalsIgnoreCase(String.valueOf(value)));
    }

    public void audit(Long keyId, String requestId, String method, String path, String remoteIp, String userAgent, int status, long durationMs) {
        jdbc.update("INSERT INTO website_automation_call (key_id,request_id,method,path,remote_ip,user_agent,status_code,duration_ms,created_at) VALUES (?,?,?,?,?,?,?,?,NOW())",
                keyId, truncate(requestId, 128), method, truncate(path, 512), truncate(remoteIp, 64), truncate(userAgent, 255), status, durationMs);
    }

    public void auditDetails(String requestId, String runId, String revision, String reason, String idem, boolean replayed) {
        jdbc.update("UPDATE website_automation_call SET run_id=?,source_revision=?,change_reason=?,idempotency_key=?,replayed=? WHERE request_id=?",truncate(runId,128),truncate(revision,128),truncate(reason,500),truncate(idem,128),replayed,requestId);
    }

    public List<Map<String, Object>> calls(Long keyId, int page, int size) {
        return calls(keyId,page,size,null,false);
    }
    public List<Map<String,Object>> calls(Long keyId,int page,int size,String runId,boolean failuresOnly){
        int safeSize = Math.min(100, Math.max(1, size));
        int offset = Math.min(1_000_000, Math.max(0, page)) * safeSize;
        return jdbc.queryForList("SELECT * FROM website_automation_call WHERE (? IS NULL OR key_id=?) AND (? IS NULL OR run_id=?) AND (?=0 OR status_code>=400) ORDER BY id DESC LIMIT ? OFFSET ?",keyId,keyId,runId,runId,failuresOnly?1:0,safeSize,offset);
    }

    private String truncate(String value, int max) { return value == null ? null : value.substring(0, Math.min(value.length(), max)); }
    private String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(64);
            for (byte b : digest) hex.append(String.format("%02x", b & 0xff));
            return hex.toString();
        } catch (java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }

    public static class Key {
        public final long id;
        public final String name;
        public final Set<String> permissions;
        public final Set<String> productSlugs;
        Key(long id, String name, Set<String> permissions, Set<String> productSlugs) {
            this.id = id; this.name = name; this.permissions = permissions; this.productSlugs = productSlugs;
        }
    }
}

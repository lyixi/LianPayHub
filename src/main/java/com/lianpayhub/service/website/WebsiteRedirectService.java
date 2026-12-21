package com.lianpayhub.service.website;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.website.WebsiteRedirect;
import com.lianpayhub.repository.WebsiteRedirectRepository;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.util.UriUtils;

@Service
public class WebsiteRedirectService {
    private static final List<String> RESERVED = Arrays.asList("/admin", "/admin-ui", "/console", "/website-admin",
            "/official-app", "/official-ui", "/actuator", "/api", "/internal", "/public", "/v1", "/mcp",
            "/account-purchase", "/purchase-ui", "/p", "/pay.html", "/error", "/swagger-ui", "/v3", "/webjars");
    private final WebsiteRedirectRepository repository;
    private final JdbcTemplate jdbc;
    private Map<String, WebsiteRedirect> active = Collections.emptyMap();
    private long loadedAt;
    private boolean loaded;

    public WebsiteRedirectService(WebsiteRedirectRepository repository, JdbcTemplate jdbc) {
        this.repository = repository;
        this.jdbc = jdbc;
    }

    public List<WebsiteRedirect> list() {
        return repository.findAllByOrderByIdDesc();
    }

    public List<WebsiteRedirect> list(int page, int size) {
        return repository.findAll(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"))).getContent();
    }

    public WebsiteRedirect get(Long id) {
        return require(id);
    }

    @Transactional
    public WebsiteRedirect save(Long id, String oldUrl, String newUrl, Integer status, Boolean enabled) {
        URI source = parse(oldUrl);
        URI target = parse(newUrl);
        if (source.getRawFragment() != null) throw invalid("旧链接不能包含页面锚点");
        String sourcePath = path(source);
        if (!eligible(sourcePath)) throw invalid("该路径由系统保留");
        String host = host(source);
        String match = key(host, sourcePath, source.getRawQuery());
        int statusCode = status == null ? 301 : status;
        if (statusCode != 301 && statusCode != 302) throw invalid("跳转状态只能是 301 或 302");
        lockRedirectWrites();
        WebsiteRedirect rule = id == null ? new WebsiteRedirect() : require(id);
        rule.configure(digest(match), source.toASCIIString(), target.toASCIIString(), statusCode, !Boolean.FALSE.equals(enabled));
        if ((!target.isAbsolute() || (host != null && host.equals(host(target))))
                && sourcePath.equals(path(target))
                && (query(source.getRawQuery()) == null || Objects.equals(query(source.getRawQuery()), query(target.getRawQuery())))) {
            throw invalid("旧链接与目标链接会形成循环");
        }
        try {
            WebsiteRedirect saved = repository.saveAndFlush(rule);
            if (saved.isEnabled()) {
                Map<String, WebsiteRedirect> rules = index(repository.findByEnabledTrue());
                if (cyclic(rules, saved, host)) {
                    throw invalid("该规则与已有跳转形成循环");
                }
            }
            invalidateOnCommit();
            return saved;
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(ErrorCode.CONFLICT, "这个旧链接已有跳转规则");
        }
    }

    @Transactional
    public void delete(Long id) {
        lockRedirectWrites();
        repository.delete(require(id));
        invalidateOnCommit();
    }

    private void lockRedirectWrites() {
        jdbc.queryForObject("SELECT id FROM website_mcp_write_lock WHERE id=1 FOR UPDATE", Integer.class);
    }

    public WebsiteRedirect resolve(String hostname, int port, String scheme, String requestPath, String rawQuery) {
        if (!eligible(requestPath)) return null;
        String authority = authority(hostname, port, scheme);
        Map<String, WebsiteRedirect> rules = activeRules();
        WebsiteRedirect rule = lookup(rules, authority, requestPath, rawQuery, true);
        return rule != null && !cyclic(rules, rule, authority) ? rule : null;
    }

    private synchronized Map<String, WebsiteRedirect> activeRules() {
        if (!loaded || System.nanoTime() - loadedAt >= TimeUnit.SECONDS.toNanos(10)) {
            active = index(repository.findByEnabledTrue());
            loadedAt = System.nanoTime();
            loaded = true;
        }
        return active;
    }

    private void invalidateOnCommit() {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() {
                synchronized (WebsiteRedirectService.this) { loaded = false; }
            }
        });
    }

    private Map<String, WebsiteRedirect> index(List<WebsiteRedirect> rules) {
        Map<String, WebsiteRedirect> map = new HashMap<>();
        for (WebsiteRedirect rule : rules) {
            URI source = URI.create(rule.getSourceUrl());
            map.put(key(host(source), path(source), source.getRawQuery()), rule);
        }
        return map;
    }

    private boolean cyclic(Map<String, WebsiteRedirect> rules, WebsiteRedirect first, String requestHost) {
        Set<Long> visited = new HashSet<>();
        String origin = requestHost;
        WebsiteRedirect next = first;
        while (next != null) {
            if (!visited.add(next.getId())) return true;
            URI target = URI.create(next.getTargetUrl());
            if (target.isAbsolute()) requestHost = host(target);
            next = lookup(rules, requestHost, path(target), target.getRawQuery(), Objects.equals(origin, requestHost));
        }
        return false;
    }

    private WebsiteRedirect lookup(Map<String, WebsiteRedirect> rules, String host, String path, String query, boolean relative) {
        WebsiteRedirect rule = host == null ? null : rules.get(key(host, path, query));
        if (rule == null && host != null && query != null) rule = rules.get(key(host, path, null));
        if (rule != null || !relative) return rule;
        rule = rules.get(key(null, path, query));
        return rule != null || query == null ? rule : rules.get(key(null, path, null));
    }

    private URI parse(String value) {
        if (value == null || value.trim().isEmpty() || value.length() > 2048
                || value.chars().anyMatch(Character::isISOControl) || value.indexOf('\\') >= 0
                || value.toLowerCase(Locale.ROOT).matches(".*%(?:0[ad]|5c).*")) {
            throw invalid("请输入有效的 HTTP(S) 链接或站内路径");
        }
        try {
            URI uri = new URI(value.trim());
            if (!uri.isAbsolute() && !value.trim().startsWith("/")) uri = new URI("/" + value.trim());
            uri = URI.create(uri.normalize().toASCIIString());
            if (uri.toString().length() <= 2048 && (uri.isAbsolute()
                    ? ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                        && uri.getHost() != null && uri.getRawUserInfo() == null && uri.getPort() <= 65535
                    : uri.getRawAuthority() == null && safeLocalPath(uri.toString()))) return uri;
        } catch (IllegalArgumentException | java.net.URISyntaxException ignored) {
            // Return a validation error without echoing the raw address.
        }
        throw invalid("请输入有效的 HTTP(S) 链接或站内路径");
    }

    private boolean safeLocalPath(String raw) {
        String lower = raw.toLowerCase(Locale.ROOT);
        return raw.startsWith("/") && !raw.startsWith("//") && !lower.startsWith("/%2f") && !lower.startsWith("/%5c")
                && !raw.startsWith("/../") && !raw.equals("/..");
    }

    private boolean eligible(String path) {
        if (!safeLocalPath(path)) return false;
        try {
            String decoded = UriUtils.decode(path, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
            if (!safeLocalPath(decoded) || decoded.indexOf('\\') >= 0 || decoded.indexOf(';') >= 0
                    || decoded.endsWith("/.") || decoded.endsWith("/..") || decoded.contains("/./") || decoded.contains("/../"))
                return false;
            return RESERVED.stream().noneMatch(prefix -> decoded.equals(prefix) || decoded.startsWith(prefix + "/"));
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private String key(String host, String path, String rawQuery) {
        String query = query(rawQuery);
        return (host == null ? "" : host) + path + (query == null ? "" : "?" + query);
    }

    private String query(String value) {
        if (value == null || value.isEmpty()) return null;
        String[] parts = value.split("&", -1);
        Arrays.sort(parts);
        return String.join("&", parts);
    }

    private String path(URI uri) {
        String path = uri.getRawPath();
        return path == null || path.isEmpty() ? "/" : path;
    }

    private String host(URI uri) {
        return authority(uri.getHost(), uri.getPort(), uri.getScheme());
    }

    private String authority(String host, int port, String scheme) {
        if (host == null) return null;
        String name = host.toLowerCase(Locale.ROOT);
        boolean defaultPort = ("http".equalsIgnoreCase(scheme) && port == 80) || ("https".equalsIgnoreCase(scheme) && port == 443);
        return port < 0 || defaultPort ? name : name + ":" + port;
    }

    private WebsiteRedirect require(Long id) {
        return repository.findById(id).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "跳转规则不存在"));
    }

    private BusinessException invalid(String message) {
        return new BusinessException(ErrorCode.BAD_REQUEST, message);
    }

    private String digest(String match) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(match.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(64);
            for (byte value : bytes) hex.append(Character.forDigit((value & 0xff) >>> 4, 16)).append(Character.forDigit(value & 15, 16));
            return hex.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}

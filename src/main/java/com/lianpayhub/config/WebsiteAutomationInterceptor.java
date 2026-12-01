package com.lianpayhub.config;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.service.website.WebsiteAutomationKeyService;
import com.lianpayhub.service.website.WebsiteAutomationKeyService.Key;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class WebsiteAutomationInterceptor implements HandlerInterceptor {
    public static final String KEY_ATTRIBUTE = "websiteAutomationKey";
    private final WebsiteAutomationKeyService keys;
    public WebsiteAutomationInterceptor(WebsiteAutomationKeyService keys) { this.keys = keys; }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equals(request.getMethod())) return true;
        request.setAttribute("websiteAutomationStart", System.nanoTime());
        String requestId = request.getHeader("X-Request-Id");
        if (requestId == null || !requestId.matches("[A-Za-z0-9_.:-]{1,128}")) requestId = java.util.UUID.randomUUID().toString();
        request.setAttribute("websiteAutomationRequestId", requestId);
        response.setHeader("X-Request-Id", requestId);
        String secret = request.getHeader("X-API-Key");
        String bearer = request.getHeader("Authorization");
        if (secret == null && bearer != null && bearer.startsWith("Bearer ")) secret = bearer.substring(7);
        try {
            Key key = keys.authenticate(secret);
            request.setAttribute(KEY_ATTRIBUTE, key);
            String permission = permission(request.getMethod(), request.getRequestURI());
            if (permission == null) throw new BusinessException(ErrorCode.NOT_FOUND, "自动化接口不存在");
            if (!permission.isEmpty()) keys.require(key, permission, pathProductSlug(request.getRequestURI()));
            return true;
        } catch (BusinessException ex) {
            keys.audit((request.getAttribute(KEY_ATTRIBUTE) instanceof Key) ? ((Key) request.getAttribute(KEY_ATTRIBUTE)).id : null,
                    (String) request.getAttribute("websiteAutomationRequestId"), request.getMethod(), request.getRequestURI(), request.getRemoteAddr(),
                    request.getHeader("User-Agent"), ex.errorCode().code(), elapsed(request));
            throw ex;
        }
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        if ("OPTIONS".equals(request.getMethod())) return;
        Key key = (Key) request.getAttribute(KEY_ATTRIBUTE);
        if (key != null) keys.audit(key.id, (String) request.getAttribute("websiteAutomationRequestId"), request.getMethod(), request.getRequestURI(),
                request.getRemoteAddr(), request.getHeader("User-Agent"), ex == null ? response.getStatus() : 500, elapsed(request));
    }

    private long elapsed(HttpServletRequest request) {
        return (System.nanoTime() - (Long) request.getAttribute("websiteAutomationStart")) / 1_000_000L;
    }

    private String pathProductSlug(String path) {
        String[] parts = path.split("/");
        return parts.length >= 5 && "products".equals(parts[3]) ? parts[4] : null;
    }

    public static String permission(String method, String path) {
        if ("GET".equals(method) && "/automation/website/openapi.json".equals(path)) return "";
        String[] parts = path.split("/");
        if (parts.length < 4 || !"automation".equals(parts[1]) || !"website".equals(parts[2])) return null;
        String resource = parts[3];
        if ("media".equals(resource)) return parts.length == 4 && "GET".equals(method) ? "media.read"
                : parts.length == 4 && "POST".equals(method) ? "media.upload"
                : parts.length == 5 && "PATCH".equals(method) ? "media.update"
                : parts.length == 5 && "DELETE".equals(method) ? "media.delete" : null;
        if ("site".equals(resource)) return parts.length == 4 && "GET".equals(method) ? "site.read"
                : parts.length == 4 && "PATCH".equals(method) ? "site.update" : null;
        if (!"products".equals(resource) && !"articles".equals(resource) && !"pages".equals(resource)) return null;
        if (parts.length == 4) return "GET".equals(method) ? resource + ".read" : "POST".equals(method) ? resource + ".create" : null;
        if (parts.length == 5) return "GET".equals(method) ? resource + ".read"
                : "PATCH".equals(method) ? resource + ".update" : "DELETE".equals(method) ? resource + ".delete" : null;
        if (parts.length == 6 && "status".equals(parts[5]) && "PATCH".equals(method)) return resource + ".publish";
        return null;
    }
}

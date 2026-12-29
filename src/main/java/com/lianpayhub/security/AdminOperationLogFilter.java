package com.lianpayhub.security;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.lianpayhub.domain.log.AdminOperationLog;
import com.lianpayhub.domain.log.LogResultStatus;
import com.lianpayhub.repository.AdminOperationLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Component
public class AdminOperationLogFilter extends OncePerRequestFilter {

    private static final Logger logger = LoggerFactory.getLogger(AdminOperationLogFilter.class);
    private static final Set<String> SENSITIVE_FIELDS = new HashSet<>(Arrays.asList(
            "password", "oldpassword", "newpassword", "appsecret", "token", "credentialjson",
            "privatekey", "appprivatekey", "merchantprivatekey", "alipaypublickey",
            "sandboxmerchantprivatekey", "prodmerchantprivatekey", "sandboxalipaypublickey", "prodalipaypublickey", "apikey",
            "merchantkey", "certpassword", "secretid", "secretkey", "accesskeyid", "accesskeysecret",
            "smtppassword", "authorizationcode"));
    private static final String BODY_OMITTED = "[request body omitted]";
    private static final int MAX_BODY_LENGTH = 65536;
    private static final int MAX_JSON_DEPTH = 64;

    private final AdminOperationLogRepository logRepository;
    private final ClientIpResolver clientIpResolver;
    private final ObjectReader bodyReader;

    public AdminOperationLogFilter(AdminOperationLogRepository logRepository, ClientIpResolver clientIpResolver,
                                   ObjectMapper objectMapper) {
        this.logRepository = logRepository;
        this.clientIpResolver = clientIpResolver;
        this.bodyReader = objectMapper.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI().substring(request.getContextPath().length());
        return !uri.startsWith("/admin/api/") || uri.equals("/admin/api/auth/login");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof AdminPrincipal)
                || (request.getContentType() != null && request.getContentType().toLowerCase().startsWith("multipart/"))) {
            Throwable failure = null;
            try {
                filterChain.doFilter(request, response);
            } catch (Throwable ex) {
                failure = ex;
                throw ex;
            } finally {
                saveLog(request, response, failure, BODY_OMITTED);
            }
            return;
        }
        CachedBodyHttpServletRequest wrapped = new CachedBodyHttpServletRequest(request);
        Throwable failure = null;
        try {
            filterChain.doFilter(wrapped, response);
        } catch (Throwable ex) {
            failure = ex;
            throw ex;
        } finally {
            saveLog(wrapped, response, failure, request.getRequestURI().substring(request.getContextPath().length()).startsWith("/admin/api/configuration-transfer/")
                    ? "[configuration transfer]" : wrapped.getCachedBodyAsString());
        }
    }

    private void saveLog(HttpServletRequest request, HttpServletResponse response, Throwable failure, String body) {
        try {
            persistLog(request, response, failure, body);
        } catch (RuntimeException | StackOverflowError ex) {
            logger.warn("Admin operation audit failed for {} ({}): {}",
                    request.getMethod(), guessTargetType(request.getRequestURI()), ex.getClass().getSimpleName());
        }
    }

    private void persistLog(HttpServletRequest request, HttpServletResponse response, Throwable failure, String body) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        AdminPrincipal principal = authentication == null ? null : asAdminPrincipal(authentication.getPrincipal());
        int status = response.getStatus();
        LogResultStatus resultStatus = failure == null && status < 400 ? LogResultStatus.SUCCESS : LogResultStatus.FAILED;
        String errorMessage = failure == null ? null : failure.getClass().getSimpleName();
        JsonNode safeBody = readSafeBody(body);
        String loggedBody = safeBody == null ? omittedBody(body) : truncate(safeBody.toString(), 2000);
        logRepository.save(new AdminOperationLog(
                principal == null ? null : principal.getAdminId(),
                principal == null ? null : principal.getUsername(),
                guessOperationType(request.getMethod(), request.getRequestURI()),
                guessTargetType(request.getRequestURI()),
                guessTargetId(request.getRequestURI()),
                request.getMethod(),
                request.getRequestURI(),
                clientIpResolver.resolve(request),
                request.getHeader("User-Agent"),
                loggedBody,
                truncate(extractConfirmReason(safeBody), 512),
                resultStatus,
                errorMessage
        ));
    }

    private AdminPrincipal asAdminPrincipal(Object principal) {
        return principal instanceof AdminPrincipal ? (AdminPrincipal) principal : null;
    }

    private String truncate(String text, int limit) {
        return text == null || text.length() <= limit ? text : text.substring(0, limit);
    }

    private String omittedBody(String body) {
        if (body == null || body.isEmpty() || "[multipart upload]".equals(body)
                || "[configuration transfer]".equals(body)) {
            return body;
        }
        return BODY_OMITTED;
    }

    private JsonNode readSafeBody(String body) {
        if (body == null || body.isEmpty() || body.length() > MAX_BODY_LENGTH) {
            return null;
        }
        try {
            JsonNode json = bodyReader.readTree(body);
            return json != null && json.isContainerNode() && maskSensitiveFields(json, 0) ? json : null;
        } catch (JsonProcessingException | StackOverflowError ex) {
            return null;
        }
    }

    private boolean maskSensitiveFields(JsonNode node, int depth) {
        if (depth > MAX_JSON_DEPTH) {
            return false;
        }
        if (node.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                if (SENSITIVE_FIELDS.contains(field.getKey().toLowerCase(Locale.ROOT))) {
                    ((ObjectNode) node).set(field.getKey(), TextNode.valueOf("******"));
                } else if (!maskSensitiveFields(field.getValue(), depth + 1)) {
                    return false;
                }
            }
        } else if (node.isArray()) {
            for (JsonNode item : node) {
                if (!maskSensitiveFields(item, depth + 1)) {
                    return false;
                }
            }
        }
        return true;
    }

    private String extractConfirmReason(JsonNode body) {
        if (body != null) {
            Iterator<Map.Entry<String, JsonNode>> fields = body.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                if (("confirmReason".equalsIgnoreCase(field.getKey()) || "reason".equalsIgnoreCase(field.getKey()))
                        && field.getValue().isTextual()) {
                    return field.getValue().asText();
                }
            }
        }
        return null;
    }

    private String guessOperationType(String method, String uri) {
        if ("GET".equalsIgnoreCase(method)) {
            return "QUERY";
        }
        if (uri.endsWith("/reset-secret")) {
            return "RESET_SECRET";
        }
        if (uri.endsWith("/device-code")) {
            return "CHANGE_DEVICE_CODE";
        }
        if (uri.endsWith("/mark-paid")) {
            return "MARK_ORDER_PAID";
        }
        if (uri.endsWith("/close")) {
            return "CLOSE_ORDER";
        }
        if (uri.endsWith("/mark-success")) {
            return "MARK_REFUND_SUCCESS";
        }
        if (uri.endsWith("/mark-failed")) {
            return "MARK_REFUND_FAILED";
        }
        if (uri.endsWith("/cancel")) {
            return "CANCEL_MEMBER";
        }
        if (uri.endsWith("/unbind")) {
            return "UNBIND_DEVICE";
        }
        if (uri.endsWith("/status")) {
            return "CHANGE_STATUS";
        }
        if ("POST".equalsIgnoreCase(method)) {
            return "CREATE";
        }
        if ("PUT".equalsIgnoreCase(method) || "PATCH".equalsIgnoreCase(method)) {
            return "UPDATE";
        }
        if ("DELETE".equalsIgnoreCase(method)) {
            return "DELETE";
        }
        return "OTHER";
    }

    private String guessTargetType(String uri) {
        String[] parts = uri.split("/");
        return parts.length > 2 ? parts[2] : null;
    }

    private String guessTargetId(String uri) {
        String[] parts = uri.split("/");
        return parts.length > 3 ? parts[3] : null;
    }
}

package com.lianpayhub.security;

import com.lianpayhub.domain.admin.AdminPermissions;
import com.lianpayhub.domain.admin.AdminRole;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/** Spring Security authenticates the caller. MVC enforces the selected handler's policy. */
public final class AdminPermissionInterceptor implements HandlerInterceptor {
    private static final Set<String> WEBSITE = Set.copyOf(AdminPermissions.all(AdminRole.WEBSITE_ADMIN));
    private static final Set<String> BACKEND = Set.copyOf(AdminPermissions.all(AdminRole.BACKEND_ADMIN));
    private final JsonAccessDeniedHandler denied;

    public AdminPermissionInterceptor(JsonAccessDeniedHandler denied) {
        this.denied = denied;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        AdminPrincipal admin = auth != null && auth.isAuthenticated()
                && auth.getPrincipal() instanceof AdminPrincipal principal ? principal : null;
        if (handler instanceof HandlerMethod method && allowed(admin, method.getMethodAnnotation(AdminAccess.class))) {
            return true;
        }
        denied.handle(request, response, new AccessDeniedException("Admin access denied"));
        return false;
    }

    static boolean allowed(AdminPrincipal admin, AdminAccess policy) {
        if (policy == null) return false;
        if (policy.scope() != AdminAccess.Scope.PERMISSIONS) {
            if (policy.value().length != 0 || policy.fullWebsite()) return false;
            return switch (policy.scope()) {
                case LOGIN -> true;
                case SELF -> admin != null && admin.getRole() != null;
                case SUPER_ADMIN -> admin != null && admin.getRole() == AdminRole.SUPER_ADMIN;
                default -> false;
            };
        }
        if (admin == null || admin.getRole() == null) return false;
        List<String> required = List.of(policy.value());
        if (required.isEmpty()) return false;
        boolean website = WEBSITE.containsAll(required);
        if (!website && (!BACKEND.containsAll(required) || policy.fullWebsite())) return false;
        if (admin.getRole() == AdminRole.SUPER_ADMIN) return true;
        AdminRole role = website ? AdminRole.WEBSITE_ADMIN : AdminRole.BACKEND_ADMIN;
        return admin.getRole() == role && admin.getPermissions().containsAll(required)
                && (!policy.fullWebsite() || admin.getPermissions().containsAll(WEBSITE));
    }
}

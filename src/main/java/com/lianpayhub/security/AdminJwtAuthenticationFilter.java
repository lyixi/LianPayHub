package com.lianpayhub.security;

import com.lianpayhub.domain.admin.AdminUser;
import com.lianpayhub.repository.AdminUserRepository;
import com.lianpayhub.service.security.JwtService;
import io.jsonwebtoken.Claims;
import java.io.IOException;
import java.util.List;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class AdminJwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final AdminUserRepository adminUserRepository;

    public AdminJwtAuthenticationFilter(JwtService jwtService, AdminUserRepository adminUserRepository) {
        this.jwtService = jwtService;
        this.adminUserRepository = adminUserRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String token = resolveBearerToken(request);
        if (token != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            boolean authenticated = authenticate(token);
            if (!authenticated && isProtectedAdminPath(request)) {
                writeUnauthorized(response);
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    private String resolveBearerToken(HttpServletRequest request) {
        String authorization = request.getHeader("Authorization");
        if (!StringUtils.hasText(authorization) || !authorization.startsWith("Bearer ")) {
            return null;
        }
        return authorization.substring(7);
    }

    private boolean isProtectedAdminPath(HttpServletRequest request) {
        String uri = request.getRequestURI().substring(request.getContextPath().length());
        return uri.startsWith("/admin/api/") && !uri.equals("/admin/api/auth/login");
    }

    private boolean authenticate(String token) {
        try {
            Claims claims = jwtService.parse(token);
            if (!"ADMIN".equals(claims.get("type", String.class))) {
                return false;
            }
            Long adminId = Long.valueOf(claims.getSubject());
            Integer tokenPasswordVersion = claims.get("passwordVersion", Integer.class);
            AdminUser adminUser = adminUserRepository.findById(adminId).orElse(null);
            if (adminUser == null || !adminUser.isEnabled() || adminUser.getRole() == null || !StringUtils.hasText(adminUser.getPasswordHash())) {
                return false;
            }
            if (tokenPasswordVersion == null || !tokenPasswordVersion.equals(adminUser.getPasswordVersion())) {
                return false;
            }
            AdminPrincipal principal = new AdminPrincipal(adminId, adminUser.getUsername(),
                    adminUser.getRole(), adminUser.getPermissions());
            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                    principal,
                    null,
                    List.of(new SimpleGrantedAuthority("ROLE_ADMIN"),
                            new SimpleGrantedAuthority("ROLE_" + adminUser.getRole().name()))
            );
            SecurityContextHolder.getContext().setAuthentication(authentication);
            return true;
        } catch (RuntimeException ignored) {
            SecurityContextHolder.clearContext();
            return false;
        }
    }

    private void writeUnauthorized(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"code\":401,\"message\":\"未登录或登录已过期\",\"data\":null}");
    }
}

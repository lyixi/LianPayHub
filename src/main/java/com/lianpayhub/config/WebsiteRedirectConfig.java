package com.lianpayhub.config;

import com.lianpayhub.domain.website.WebsiteRedirect;
import com.lianpayhub.service.website.WebsiteRedirectService;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebsiteRedirectConfig implements WebMvcConfigurer {
    private final WebsiteRedirectService redirects;

    public WebsiteRedirectConfig(WebsiteRedirectService redirects) {
        this.redirects = redirects;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                if (request.getDispatcherType() != DispatcherType.REQUEST
                        || (!"GET".equals(request.getMethod()) && !"HEAD".equals(request.getMethod()))) return true;
                String path = request.getRequestURI().substring(request.getContextPath().length());
                WebsiteRedirect redirect = redirects.resolve(request.getServerName(), request.getServerPort(),
                        request.getScheme(), path, request.getQueryString());
                if (redirect == null) return true;
                response.setStatus(redirect.getStatusCode());
                String target = redirect.getTargetUrl();
                response.setHeader("Location", target.startsWith("/") ? request.getContextPath() + target : target);
                return false;
            }
        });
    }
}

package com.lianpayhub.config;

import com.lianpayhub.security.AdminPermissionInterceptor;
import com.lianpayhub.security.JsonAccessDeniedHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class AdminConsoleResourceConfig implements WebMvcConfigurer {

    private final AdminPermissionInterceptor permissions;

    public AdminConsoleResourceConfig(JsonAccessDeniedHandler denied) {
        permissions = new AdminPermissionInterceptor(denied);
    }

    @Override
    public void addInterceptors(org.springframework.web.servlet.config.annotation.InterceptorRegistry registry) {
        registry.addInterceptor(permissions).addPathPatterns("/admin/api/**");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/console/**")
                .addResourceLocations("classpath:/static/admin-ui/");
    }
}

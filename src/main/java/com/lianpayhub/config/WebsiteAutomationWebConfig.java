package com.lianpayhub.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebsiteAutomationWebConfig implements WebMvcConfigurer {
    private final WebsiteAutomationInterceptor interceptor;
    public WebsiteAutomationWebConfig(WebsiteAutomationInterceptor interceptor) { this.interceptor = interceptor; }
    @Override public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(interceptor).addPathPatterns("/automation/website/**");
    }
}

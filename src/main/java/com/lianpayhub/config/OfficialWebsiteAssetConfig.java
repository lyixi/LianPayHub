package com.lianpayhub.config;

import java.time.Duration;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class OfficialWebsiteAssetConfig implements WebMvcConfigurer {
    private static final String STATIC_PATH = "/official-app/_next/static/";

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Only Next's content-addressed chunks, styles and fonts can be cached for a year.
        for (String directory : new String[] {"chunks", "css", "media"}) {
            String path = STATIC_PATH + directory + "/";
            registry.addResourceHandler(path + "**")
                    .addResourceLocations("classpath:/static" + path)
                    .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic());
        }
    }
}

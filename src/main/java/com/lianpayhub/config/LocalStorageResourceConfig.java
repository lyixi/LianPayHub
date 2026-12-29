package com.lianpayhub.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Paths;

/**
 * 仅在本地存储模式下生效。
 * 仅公开官网媒体和头像，私有同步文件由限时下载接口处理。
 * 生产环境使用 OSS 签名 URL，无需此配置。
 */
@Configuration
@ConditionalOnProperty(name = "lianpayhub.storage.backend", havingValue = "local", matchIfMissing = true)
public class LocalStorageResourceConfig implements WebMvcConfigurer {

    private final StorageProperties props;

    public LocalStorageResourceConfig(StorageProperties props) {
        this.props = props;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        for (String folder : new String[]{"website", "avatars"}) {
            String location = Paths.get(props.getLocalPath(), folder).toAbsolutePath().normalize().toUri().toString();
            registry.addResourceHandler("/files/" + folder + "/**")
                    .addResourceLocations(location.endsWith("/") ? location : location + "/");
        }
    }
}

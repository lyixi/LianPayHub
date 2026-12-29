package com.lianpayhub.bootstrap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
@Profile("prod")
public class ProductionConfigurationWarnings implements ApplicationRunner {
    private static final Logger LOG = LoggerFactory.getLogger(ProductionConfigurationWarnings.class);
    private final DataSourceProperties database;

    public ProductionConfigurationWarnings(DataSourceProperties database) {
        this.database = database;
    }

    @Override
    public void run(ApplicationArguments args) {
        if ("root".equalsIgnoreCase(database.getUsername()) || !StringUtils.hasText(database.getPassword())) {
            LOG.warn("安全警告：生产数据库使用 root 账号或未配置密码，请为官网设置独立的受限账号和密码。");
        }
    }
}

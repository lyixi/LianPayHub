package com.lianpayhub.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.flyway.enabled", havingValue = "false")
public class WebsiteAutomationSchemaMigration implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    public WebsiteAutomationSchemaMigration(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    @Override public void run(ApplicationArguments args) {
        // Hibernate may already have added nullable columns before this runner.
        // Record the one-time backfill so intentional empty/null settings survive restarts.
        jdbc.execute("CREATE TABLE IF NOT EXISTS website_schema_upgrade (version VARCHAR(80) NOT NULL PRIMARY KEY, applied_at DATETIME NOT NULL) ENGINE=InnoDB");
        boolean initializeDisplay=jdbc.queryForObject("SELECT COUNT(*) FROM website_schema_upgrade WHERE version='display-settings-v32'",Integer.class)==0;
        addColumnIfMissing("website_site_settings","brand_name","VARCHAR(80) NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET brand_name=? WHERE brand_name IS NULL","懒一夕");
        addColumnIfMissing("website_site_settings","logo_url","VARCHAR(512) NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET logo_url=? WHERE logo_url IS NULL","/brand/favicon.png");
        addColumnIfMissing("website_site_settings","favicon_url","VARCHAR(512) NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET favicon_url=? WHERE favicon_url IS NULL","/brand/favicon.png");
        addColumnIfMissing("website_site_settings","seo_title","VARCHAR(200) NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET seo_title=? WHERE seo_title IS NULL","");
        addColumnIfMissing("website_site_settings","seo_description","VARCHAR(600) NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET seo_description=? WHERE seo_description IS NULL","");
        addColumnIfMissing("website_site_settings","seo_keywords","VARCHAR(600) NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET seo_keywords=? WHERE seo_keywords IS NULL","");
        addColumnIfMissing("website_site_settings","social_image_url","VARCHAR(512) NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET social_image_url=? WHERE social_image_url IS NULL","");
        addColumnIfMissing("website_site_settings","footer_signature","VARCHAR(160) NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET footer_signature=? WHERE footer_signature IS NULL","LYIXI · HANGZHOU");
        addColumnIfMissing("website_site_settings","hero_action_label","VARCHAR(80) NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET hero_action_label=? WHERE hero_action_label IS NULL","了解更多");
        addColumnIfMissing("website_site_settings","product_action_label","VARCHAR(80) NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET product_action_label=? WHERE product_action_label IS NULL","了解产品");
        addColumnIfMissing("website_site_settings","company_action_label","VARCHAR(80) NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET company_action_label=? WHERE company_action_label IS NULL","了解公司");
        addColumnIfMissing("website_site_settings","journal_action_label","VARCHAR(80) NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET journal_action_label=? WHERE journal_action_label IS NULL","全部文章");
        addColumnIfMissing("website_site_settings","contact_action_label","VARCHAR(80) NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET contact_action_label=? WHERE contact_action_label IS NULL","写信给我们");
        addColumnIfMissing("website_site_settings","news_heading","VARCHAR(200) NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET news_heading=? WHERE news_heading IS NULL","产品如何生长，我们如何判断。");
        addColumnIfMissing("website_site_settings","news_intro","VARCHAR(600) NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET news_intro=? WHERE news_intro IS NULL","");
        addColumnIfMissing("website_site_settings","products_empty_title","VARCHAR(200) NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET products_empty_title=? WHERE products_empty_title IS NULL","产品正在整理中。");
        addColumnIfMissing("website_site_settings","journal_empty_title","VARCHAR(200) NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET journal_empty_title=? WHERE journal_empty_title IS NULL","文章即将更新");
        addColumnIfMissing("website_site_settings","journal_empty_description","VARCHAR(600) NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET journal_empty_description=? WHERE journal_empty_description IS NULL","产品进展与团队动态将在这里持续发布。");
        addColumnIfMissing("website_site_settings","footer_products_heading","VARCHAR(80) NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET footer_products_heading=? WHERE footer_products_heading IS NULL","产品");
        addColumnIfMissing("website_site_settings","footer_links_heading","VARCHAR(80) NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET footer_links_heading=? WHERE footer_links_heading IS NULL","公司");
        addColumnIfMissing("website_site_settings","footer_contact_heading","VARCHAR(80) NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET footer_contact_heading=? WHERE footer_contact_heading IS NULL","联系");
        addColumnIfMissing("website_site_settings","footer_all_products_label","VARCHAR(80) NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET footer_all_products_label=? WHERE footer_all_products_label IS NULL","查看全部产品");
        addColumnIfMissing("website_site_settings","navigation_json","TEXT NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET navigation_json=? WHERE navigation_json IS NULL","[{\"label\":\"产品\",\"url\":\"/#products\"},{\"label\":\"公司\",\"url\":\"/about\"},{\"label\":\"动态\",\"url\":\"/news\"},{\"label\":\"联系\",\"url\":\"/#contact\"}]");
        addColumnIfMissing("website_site_settings","footer_links_json","TEXT NULL");
        if(initializeDisplay)jdbc.update("UPDATE website_site_settings SET footer_links_json=? WHERE footer_links_json IS NULL","[{\"label\":\"关于我们\",\"url\":\"/about\"},{\"label\":\"企业文化\",\"url\":\"/culture\"},{\"label\":\"新闻动态\",\"url\":\"/news\"}]");
        if(initializeDisplay)jdbc.update("INSERT IGNORE INTO website_schema_upgrade (version,applied_at) VALUES ('display-settings-v32',NOW())");
        addColumnIfMissing("website_product", "icon_url", "VARCHAR(512) NULL");
        addColumnIfMissing("website_product", "actions_json", "TEXT NULL");
        jdbc.execute("CREATE TABLE IF NOT EXISTS website_automation_key (id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, name VARCHAR(100) NOT NULL, key_prefix VARCHAR(24) NOT NULL, secret_hash CHAR(64) NOT NULL, permissions VARCHAR(1000) NOT NULL, product_slugs VARCHAR(2000) NULL, expires_at DATETIME NULL, enabled BIT NOT NULL DEFAULT b'1', created_at DATETIME NOT NULL, updated_at DATETIME NOT NULL, UNIQUE KEY uk_website_automation_key_prefix (key_prefix)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        addColumnIfMissing("website_automation_key", "product_slugs", "VARCHAR(2000) NULL");
        addColumnIfMissing("website_automation_key", "enabled", "BIT NOT NULL DEFAULT b'1'");
        if (columnExists("website_automation_key", "product_slug")) {
            jdbc.update("UPDATE website_automation_key SET product_slugs=product_slug WHERE product_slugs IS NULL AND product_slug IS NOT NULL");
        }
        if (columnExists("website_automation_key", "revoked_at")) {
            jdbc.update("UPDATE website_automation_key SET enabled=b'0' WHERE revoked_at IS NOT NULL");
        }
        jdbc.execute("CREATE TABLE IF NOT EXISTS website_automation_call (id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, key_id BIGINT NULL, request_id VARCHAR(128) NULL, method VARCHAR(10) NOT NULL, path VARCHAR(512) NOT NULL, remote_ip VARCHAR(64) NULL, user_agent VARCHAR(255) NULL, status_code INT NOT NULL, duration_ms BIGINT NOT NULL, created_at DATETIME NOT NULL, KEY idx_website_automation_call_key_time (key_id, created_at), KEY idx_website_automation_call_time (created_at)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        addColumnIfMissing("website_media", "sha256", "VARCHAR(64) NULL");
        addColumnIfMissing("website_media", "product_slug", "VARCHAR(80) NULL");
        jdbc.execute("CREATE TABLE IF NOT EXISTS website_mcp_write_lock (id INT NOT NULL PRIMARY KEY) ENGINE=InnoDB");
        jdbc.update("INSERT IGNORE INTO website_mcp_write_lock (id) VALUES (1)");
        addColumnIfMissing("website_automation_call", "run_id", "VARCHAR(128) NULL");
        addColumnIfMissing("website_automation_call", "source_revision", "VARCHAR(128) NULL");
        addColumnIfMissing("website_automation_call", "change_reason", "VARCHAR(500) NULL");
        addColumnIfMissing("website_automation_call", "idempotency_key", "VARCHAR(128) NULL");
        addColumnIfMissing("website_automation_call", "replayed", "BIT NOT NULL DEFAULT b'0'");
        jdbc.execute("CREATE TABLE IF NOT EXISTS website_mcp_idempotency (key_id BIGINT NOT NULL, idempotency_key VARCHAR(128) NOT NULL, request_hash CHAR(64) NOT NULL, response_json MEDIUMTEXT NULL, created_at DATETIME NOT NULL, PRIMARY KEY (key_id,idempotency_key), KEY idx_website_mcp_idempotency_created (created_at)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        jdbc.execute("CREATE TABLE IF NOT EXISTS website_product_release (id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, product_slug VARCHAR(80) NOT NULL, channel VARCHAR(64) NOT NULL, version VARCHAR(80) NOT NULL, media_id BIGINT NOT NULL, file_name VARCHAR(255) NOT NULL, url VARCHAR(512) NOT NULL, sha256 CHAR(64) NULL, size_bytes BIGINT NOT NULL, active BIT NOT NULL DEFAULT b'0', source_revision VARCHAR(128) NULL, change_reason VARCHAR(500) NULL, key_id BIGINT NULL, created_at DATETIME NOT NULL, UNIQUE KEY uk_website_release_version (product_slug,channel,version), KEY idx_website_release_media (media_id), KEY idx_website_release_product (product_slug,channel,created_at)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
    }
    private void addColumnIfMissing(String table, String column, String definition) {
        if (!columnExists(table, column)) jdbc.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
    }
    private boolean columnExists(String table, String column) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name=? AND column_name=?", Integer.class, table, column);
        return count != null && count > 0;
    }
}

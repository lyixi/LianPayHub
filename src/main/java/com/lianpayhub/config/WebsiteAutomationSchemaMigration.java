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

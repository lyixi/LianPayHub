ALTER TABLE website_media ADD COLUMN sha256 VARCHAR(64) NULL;
ALTER TABLE website_media ADD COLUMN product_slug VARCHAR(80) NULL;

CREATE TABLE IF NOT EXISTS website_mcp_write_lock (id INT NOT NULL PRIMARY KEY) ENGINE=InnoDB;
INSERT IGNORE INTO website_mcp_write_lock (id) VALUES (1);

ALTER TABLE website_automation_call ADD COLUMN run_id VARCHAR(128) NULL;
ALTER TABLE website_automation_call ADD COLUMN source_revision VARCHAR(128) NULL;
ALTER TABLE website_automation_call ADD COLUMN change_reason VARCHAR(500) NULL;
ALTER TABLE website_automation_call ADD COLUMN idempotency_key VARCHAR(128) NULL;
ALTER TABLE website_automation_call ADD COLUMN replayed BIT NOT NULL DEFAULT b'0';

CREATE TABLE IF NOT EXISTS website_mcp_idempotency (
    key_id BIGINT NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_hash CHAR(64) NOT NULL,
    response_json MEDIUMTEXT NULL,
    created_at DATETIME NOT NULL,
    PRIMARY KEY (key_id, idempotency_key),
    KEY idx_website_mcp_idempotency_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS website_product_release (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    product_slug VARCHAR(80) NOT NULL,
    channel VARCHAR(64) NOT NULL,
    version VARCHAR(80) NOT NULL,
    media_id BIGINT NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    url VARCHAR(512) NOT NULL,
    sha256 CHAR(64) NULL,
    size_bytes BIGINT NOT NULL,
    active BIT NOT NULL DEFAULT b'0',
    source_revision VARCHAR(128) NULL,
    change_reason VARCHAR(500) NULL,
    key_id BIGINT NULL,
    created_at DATETIME NOT NULL,
    UNIQUE KEY uk_website_release_version (product_slug, channel, version),
    KEY idx_website_release_media (media_id),
    KEY idx_website_release_product (product_slug, channel, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

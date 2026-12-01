CREATE TABLE IF NOT EXISTS website_automation_key (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    key_prefix VARCHAR(24) NOT NULL,
    secret_hash CHAR(64) NOT NULL,
    permissions VARCHAR(1000) NOT NULL,
    product_slugs VARCHAR(2000) NULL,
    expires_at DATETIME NULL,
    enabled BIT NOT NULL DEFAULT b'1',
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    UNIQUE KEY uk_website_automation_key_prefix (key_prefix)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS website_automation_call (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    key_id BIGINT NULL,
    request_id VARCHAR(128) NULL,
    method VARCHAR(10) NOT NULL,
    path VARCHAR(512) NOT NULL,
    remote_ip VARCHAR(64) NULL,
    user_agent VARCHAR(255) NULL,
    status_code INT NOT NULL,
    duration_ms BIGINT NOT NULL,
    created_at DATETIME NOT NULL,
    KEY idx_website_automation_call_key_time (key_id, created_at),
    KEY idx_website_automation_call_time (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

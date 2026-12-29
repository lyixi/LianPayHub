CREATE TABLE IF NOT EXISTS website_counter (
    counter_key VARCHAR(160) NOT NULL PRIMARY KEY,
    hits BIGINT NOT NULL,
    expires_ms BIGINT NULL,
    INDEX idx_counter_expiry (expires_ms)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

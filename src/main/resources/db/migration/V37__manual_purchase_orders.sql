ALTER TABLE payment_order ADD COLUMN membership_duration_days INT NULL;
ALTER TABLE app_info ADD COLUMN vip_purchase_enabled BIT(1) NOT NULL DEFAULT 0,
    ADD COLUMN points_purchase_enabled BIT(1) NOT NULL DEFAULT 0;
CREATE TABLE purchase_session (
    token_hash CHAR(64) PRIMARY KEY,
    app_id VARCHAR(64) NOT NULL,
    user_id BIGINT NOT NULL,
    token_version BIGINT NULL,
    expires_at DATETIME NOT NULL,
    INDEX idx_purchase_session_expiry (expires_at)
);

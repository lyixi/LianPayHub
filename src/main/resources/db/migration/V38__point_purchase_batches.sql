ALTER TABLE app_info ADD COLUMN point_validity_days INT NOT NULL DEFAULT 365;
ALTER TABLE payment_order ADD COLUMN point_validity_days INT NULL;
ALTER TABLE app_info ADD COLUMN independent_point_wallet BIT(1) NOT NULL DEFAULT 0;
ALTER TABLE payment_order ADD COLUMN point_wallet_id VARCHAR(64) NULL;
ALTER TABLE ai_point_ledger ADD COLUMN wallet_id VARCHAR(64) NOT NULL DEFAULT '__ACCOUNT__';
CREATE TABLE ai_point_purchase_batch (
    order_id BIGINT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    wallet_id VARCHAR(64) NOT NULL,
    granted_points DECIMAL(24,6) NOT NULL,
    remaining_points DECIMAL(24,6) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    INDEX idx_point_purchase_batch_wallet (user_id, wallet_id, expires_at, order_id)
);

ALTER TABLE ai_point_purchase_batch
    DROP PRIMARY KEY,
    MODIFY order_id BIGINT NULL,
    ADD COLUMN id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY FIRST,
    ADD COLUMN benefit_type VARCHAR(8) NULL,
    ADD UNIQUE KEY uk_point_batch_order (order_id),
    DROP INDEX idx_point_purchase_batch_wallet,
    ADD INDEX idx_point_purchase_batch_wallet (user_id, wallet_id, expires_at, id);

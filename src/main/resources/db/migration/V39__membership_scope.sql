ALTER TABLE app_info ADD COLUMN shared_membership BIT(1) NOT NULL DEFAULT 0;
ALTER TABLE payment_order ADD COLUMN membership_scope VARCHAR(64) NULL;
CREATE INDEX idx_ai_point_ledger_wallet ON ai_point_ledger (user_id, wallet_id, id);

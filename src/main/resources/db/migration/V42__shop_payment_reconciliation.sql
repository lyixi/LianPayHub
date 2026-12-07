ALTER TABLE payment_order ADD COLUMN last_reconcile_at DATETIME NULL;
CREATE INDEX idx_order_reconcile ON payment_order (pay_channel, pay_status, expire_at);

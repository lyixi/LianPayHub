ALTER TABLE ai_point_account
    MODIFY COLUMN balance_points DECIMAL(24,6) NOT NULL DEFAULT 0;

ALTER TABLE ai_point_ledger
    MODIFY COLUMN delta_points DECIMAL(24,6) NOT NULL,
    MODIFY COLUMN balance_after DECIMAL(24,6) NOT NULL;

-- Apply before starting the version that adds ai_credit_amount to payment_order.
ALTER TABLE payment_order ADD COLUMN ai_credit_amount INT NULL;

CREATE TABLE IF NOT EXISTS ai_point_account (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    app_id VARCHAR(64) NOT NULL,
    balance_points BIGINT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_point_account_user_app (user_id, app_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS ai_point_ledger (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    app_id VARCHAR(64) NOT NULL,
    platform_id BIGINT NULL,
    request_key VARCHAR(128) NOT NULL,
    operation_id VARCHAR(128) NULL,
    model_name VARCHAR(191) NULL,
    ace_credits DECIMAL(18,8) NULL,
    multiplier DECIMAL(12,6) NULL,
    delta_points BIGINT NOT NULL,
    balance_after BIGINT NOT NULL,
    entry_type VARCHAR(24) NOT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_point_ledger_request (request_key),
    KEY idx_ai_point_ledger_user_app (user_id, app_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

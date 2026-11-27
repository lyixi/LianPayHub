CREATE TABLE IF NOT EXISTS ace_model_price (
    id BIGINT NOT NULL AUTO_INCREMENT,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    model_key VARCHAR(191) NOT NULL,
    model_name VARCHAR(191) NOT NULL,
    provider_name VARCHAR(128),
    modality VARCHAR(32) NOT NULL,
    price_unit VARCHAR(64),
    pricing_kind VARCHAR(32),
    pricing_json LONGTEXT NOT NULL,
    active BIT NOT NULL,
    last_synced_at DATETIME NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ace_model_price_key (model_key),
    KEY idx_ace_model_price_modality (modality, active)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS ace_credit_rate (
    id BIGINT NOT NULL AUTO_INCREMENT,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    source_id VARCHAR(64) NOT NULL,
    credit_amount DECIMAL(18,6) NOT NULL,
    price_amount DECIMAL(18,6) NOT NULL,
    unit_rate DECIMAL(18,8) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ace_credit_rate_source (source_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

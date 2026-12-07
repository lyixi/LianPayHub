CREATE TABLE IF NOT EXISTS ai_model_catalog_snapshot (
    platform_id BIGINT NOT NULL,
    models_json LONGTEXT,
    last_success_at DATETIME(6),
    last_attempt_at DATETIME(6),
    last_error VARCHAR(240),
    PRIMARY KEY (platform_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Retire platform-wide token prices; never apply these guesses to model catalogs.
UPDATE ai_provider_config
SET config_json = JSON_SET(JSON_REMOVE(config_json, '$.tokenPricing'),
    '$.apiType', COALESCE(JSON_UNQUOTE(JSON_EXTRACT(config_json, '$.apiType')), 'responses'),
    '$.billingMode', 'internal_ledger',
    '$.supportsStreaming', CAST('false' AS JSON),
    '$.modelPointPricing', COALESCE(JSON_EXTRACT(config_json, '$.modelPointPricing'),
        JSON_OBJECT('currencyToPoints', 700, 'billingMultiplier',
            COALESCE(CAST(JSON_UNQUOTE(JSON_EXTRACT(config_json, '$.tokenPricing.billingMultiplier')) AS DECIMAL(18,8)), 1.5))))
WHERE provider_code = 'moacode' AND JSON_VALID(config_json);

UPDATE ai_provider_config
SET config_json = JSON_SET(JSON_REMOVE(config_json, '$.tokenPricing'),
    '$.billingMode', 'internal_ledger',
    '$.supportsStreaming', CAST('false' AS JSON),
    '$.modelPointPricing', COALESCE(JSON_EXTRACT(config_json, '$.modelPointPricing'),
        JSON_OBJECT('currencyToPoints',
            COALESCE(1 / NULLIF(CAST(JSON_UNQUOTE(JSON_EXTRACT(config_json, '$.tokenPricing.pointValueCny')) AS DECIMAL(18,8)), 0), 100),
            'billingMultiplier', COALESCE(CAST(JSON_UNQUOTE(JSON_EXTRACT(config_json, '$.tokenPricing.billingMultiplier')) AS DECIMAL(18,8)), 1.5))))
WHERE provider_code = 'deepseek' AND JSON_VALID(config_json);

UPDATE ai_provider_config
SET base_url = 'https://moacode.org/v1',
    console_base_url = CASE WHEN console_base_url IS NULL OR console_base_url = ''
        OR console_base_url LIKE 'https://api.moacode.com%' THEN 'https://moacode.org' ELSE console_base_url END
WHERE provider_code = 'moacode' AND base_url IN ('https://api.moacode.com', 'https://api.moacode.com/v1', 'https://api.moacode.com/v1/');

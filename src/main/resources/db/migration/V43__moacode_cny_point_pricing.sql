-- Replace the former default USD conversion while retaining customized ratios.
UPDATE ai_provider_config
SET config_json = JSON_SET(config_json, '$.modelPointPricing.currencyToPoints', 100)
WHERE provider_code = 'moacode'
  AND CASE WHEN JSON_VALID(config_json) THEN
    JSON_EXTRACT(config_json, '$.modelPointPricing.currencyToPoints') = CAST('700' AS JSON)
    ELSE FALSE END;

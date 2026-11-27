-- Run after the application version with the new nullable columns has started once.
-- Hibernate adds ai_provider_config_id/default_provider; this migration drops legacy uniqueness.

UPDATE app_ai_provider_setting s
JOIN (
    SELECT provider_code, MIN(id) AS platform_id
    FROM ai_provider_config
    GROUP BY provider_code
) p ON p.provider_code = s.provider_code
SET s.ai_provider_config_id = p.platform_id
WHERE s.ai_provider_config_id IS NULL;

UPDATE app_ai_provider_setting s
JOIN (
    SELECT app_id, MIN(id) AS setting_id
    FROM app_ai_provider_setting
    WHERE enabled = 1
    GROUP BY app_id
) d ON d.setting_id = s.id
SET s.default_provider = 1
WHERE NOT EXISTS (
    SELECT 1 FROM (
        SELECT app_id FROM app_ai_provider_setting WHERE default_provider = 1
    ) existing_defaults WHERE existing_defaults.app_id = s.app_id
);

ALTER TABLE ai_provider_config
    DROP INDEX uk_ai_provider_code,
    DROP INDEX UK_2nj1m3j9eumu3bvpxmau09imn;

ALTER TABLE app_ai_provider_setting DROP INDEX uk_app_ai_provider;

-- The updated entity creates uk_app_ai_provider_instance during schema update.

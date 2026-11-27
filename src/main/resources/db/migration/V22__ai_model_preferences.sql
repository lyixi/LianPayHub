ALTER TABLE app_ai_provider_setting ADD COLUMN default_model VARCHAR(191) NULL;
ALTER TABLE user_app_binding ADD COLUMN preferred_ai_model VARCHAR(191) NULL;
ALTER TABLE user_app_binding ADD COLUMN preferred_ai_platform_id BIGINT NULL;

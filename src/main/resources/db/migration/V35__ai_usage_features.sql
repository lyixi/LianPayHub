ALTER TABLE app_info ADD COLUMN ai_feature_labels TEXT NULL;
ALTER TABLE ai_point_ledger ADD COLUMN feature_path VARCHAR(191) NULL,
    ADD COLUMN feature_label VARCHAR(1024) NULL;

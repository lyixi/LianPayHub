ALTER TABLE ai_point_benefit_defaults ADD COLUMN point_terms VARCHAR(4096) NULL;
ALTER TABLE app_info ADD COLUMN point_terms VARCHAR(4096) NULL;
ALTER TABLE product_info ADD COLUMN point_terms VARCHAR(4096) NULL;
ALTER TABLE ai_point_purchase_batch ADD COLUMN benefit_name VARCHAR(128) NULL;

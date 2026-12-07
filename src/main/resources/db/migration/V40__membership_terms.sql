ALTER TABLE product_plan ADD COLUMN membership_type VARCHAR(64) NOT NULL DEFAULT 'vip',
    ADD COLUMN membership_level INT NOT NULL DEFAULT 1, ADD COLUMN duration_months INT NULL;
ALTER TABLE payment_order ADD COLUMN shop_plan_id BIGINT NULL, ADD COLUMN shop_plan_name VARCHAR(128) NULL,
    ADD COLUMN original_price_cents INT NULL, ADD COLUMN membership_type VARCHAR(64) NULL,
    ADD COLUMN membership_level INT NULL, ADD COLUMN duration_months INT NULL;
ALTER TABLE member_info ADD COLUMN membership_type VARCHAR(64) NOT NULL DEFAULT 'vip',
    ADD COLUMN membership_level INT NOT NULL DEFAULT 1;

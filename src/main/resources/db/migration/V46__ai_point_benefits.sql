ALTER TABLE app_info
    ADD COLUMN point_welcome DECIMAL(18,6) NULL,
    ADD COLUMN point_daily DECIMAL(18,6) NULL,
    ADD COLUMN point_weekly DECIMAL(18,6) NULL,
    ADD COLUMN point_monthly DECIMAL(18,6) NULL;

ALTER TABLE product_info
    ADD COLUMN point_daily DECIMAL(18,6) NULL,
    ADD COLUMN point_weekly DECIMAL(18,6) NULL,
    ADD COLUMN point_monthly DECIMAL(18,6) NULL;

ALTER TABLE payment_order ADD COLUMN shop_product_id BIGINT NULL;
UPDATE payment_order o JOIN product_plan p ON p.id = o.shop_plan_id SET o.shop_product_id = p.product_id;

CREATE TABLE ai_point_benefit_defaults (
    id INT NOT NULL PRIMARY KEY,
    point_welcome DECIMAL(18,6) NULL,
    point_daily DECIMAL(18,6) NULL,
    point_weekly DECIMAL(18,6) NULL,
    point_monthly DECIMAL(18,6) NULL
);
INSERT INTO ai_point_benefit_defaults(id) VALUES (1);

CREATE TABLE ai_point_benefit_claim (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    wallet_id VARCHAR(64) NOT NULL,
    period_type VARCHAR(8) NOT NULL,
    period_start DATE NOT NULL,
    points DECIMAL(18,6) NOT NULL,
    UNIQUE KEY uk_ai_point_benefit_claim (user_id, wallet_id, period_type, period_start)
);

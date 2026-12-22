ALTER TABLE product_info ADD COLUMN purchase_limit INT NULL;
ALTER TABLE product_plan ADD COLUMN purchase_limit INT NULL;

ALTER TABLE payment_order
    ADD COLUMN catalog_product_id BIGINT NULL,
    ADD COLUMN catalog_plan_id BIGINT NULL,
    ADD INDEX idx_payment_order_shop_quota (app_id,user_id,shop_product_id,shop_plan_id),
    ADD INDEX idx_payment_order_catalog_quota (app_id,user_id,catalog_product_id,catalog_plan_id);

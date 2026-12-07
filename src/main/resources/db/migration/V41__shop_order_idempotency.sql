ALTER TABLE payment_order
    ADD COLUMN shop_request_key VARCHAR(64) NULL,
    ADD COLUMN shop_pay_mode VARCHAR(16) NULL,
    ADD COLUMN shop_payment_params LONGTEXT NULL,
    ADD CONSTRAINT uk_payment_order_shop_request UNIQUE (app_id, user_id, shop_request_key);

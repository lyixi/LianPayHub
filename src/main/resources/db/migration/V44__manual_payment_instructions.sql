ALTER TABLE app_info
    ADD COLUMN manual_payment_instructions VARCHAR(1000) NULL,
    ADD COLUMN purchase_support_url VARCHAR(512) NULL;

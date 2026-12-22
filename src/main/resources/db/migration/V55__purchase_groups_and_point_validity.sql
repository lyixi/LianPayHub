ALTER TABLE product_info
    ADD COLUMN display_group VARCHAR(64) NULL,
    ADD COLUMN point_validity_unit VARCHAR(16) NULL,
    ADD COLUMN point_validity_amount INT NULL;

ALTER TABLE product_plan
    ADD COLUMN point_validity_unit VARCHAR(16) NULL,
    ADD COLUMN point_validity_amount INT NULL;

ALTER TABLE payment_order
    ADD COLUMN point_validity_unit VARCHAR(16) NULL,
    ADD COLUMN point_validity_amount INT NULL;

ALTER TABLE ai_point_purchase_batch MODIFY expires_at DATETIME(6) NULL;

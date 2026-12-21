ALTER TABLE product_plan ADD COLUMN auto_price BIT(1) NOT NULL DEFAULT 0,
    ADD COLUMN auto_original_price BIT(1) NOT NULL DEFAULT 0;

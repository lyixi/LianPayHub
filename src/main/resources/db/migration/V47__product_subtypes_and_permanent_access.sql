ALTER TABLE product_info ADD COLUMN subtype_id INT NULL;

UPDATE product_info p
JOIN (
    SELECT a.id, COUNT(b.id) AS subtype_id
    FROM product_info a
    LEFT JOIN product_info b ON b.app_id = a.app_id AND b.product_type = a.product_type AND b.id < a.id
    GROUP BY a.id
) numbered ON numbered.id = p.id
SET p.subtype_id = numbered.subtype_id;

ALTER TABLE product_info ADD UNIQUE KEY uk_product_app_type_subtype (app_id, product_type, subtype_id);
ALTER TABLE payment_order ADD COLUMN permanent_membership BIT(1) NOT NULL DEFAULT 0;
CREATE INDEX idx_payment_order_shop_product ON payment_order(shop_product_id);

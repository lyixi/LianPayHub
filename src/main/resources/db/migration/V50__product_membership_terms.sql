ALTER TABLE product_info ADD COLUMN membership_type VARCHAR(64) NULL,
    ADD COLUMN membership_level INT NULL;

UPDATE product_info p
JOIN (
    SELECT product_id, COALESCE(MIN(CASE WHEN status = 'ENABLED' THEN id END), MIN(id)) AS plan_id
    FROM product_plan
    GROUP BY product_id
) selected ON selected.product_id = p.id
JOIN product_plan plan ON plan.id = selected.plan_id
SET p.membership_type = CASE WHEN p.product_type = 'VIP' THEN plan.membership_type ELSE NULL END,
    p.membership_level = CASE WHEN plan.membership_level BETWEEN 1 AND 100 THEN plan.membership_level ELSE 1 END
WHERE p.product_type IN ('VIP', 'PERMANENT_ACCESS');

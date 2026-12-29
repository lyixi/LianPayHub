ALTER TABLE admin_user ADD COLUMN admin_role VARCHAR(32) NOT NULL DEFAULT 'BACKEND_ADMIN';
-- Existing enabled accounts had full access. Keep only the oldest as the initial owner.
UPDATE admin_user SET admin_role = 'SUPER_ADMIN' WHERE status = 'ENABLED' ORDER BY id LIMIT 1;

-- NULL preserves the existing role's access on upgrade. Empty text means no grants.
ALTER TABLE admin_user ADD COLUMN admin_permissions VARCHAR(2048) NULL;

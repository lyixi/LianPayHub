ALTER TABLE user_info
    ADD COLUMN account_closed_at DATETIME NULL,
    ADD COLUMN account_data_purged_at DATETIME NULL,
    ADD COLUMN account_purge_attempted_at DATETIME NULL,
    ADD INDEX idx_user_account_cleanup (account_data_purged_at, account_closed_at);
ALTER TABLE admin_user
    ADD COLUMN failed_password_attempts INT NOT NULL DEFAULT 0,
    ADD COLUMN locked_until DATETIME NULL;

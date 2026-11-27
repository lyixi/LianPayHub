ALTER TABLE app_info ADD COLUMN single_app_account BIT NOT NULL DEFAULT b'0';
ALTER TABLE user_info ADD COLUMN account_scope VARCHAR(80) NOT NULL DEFAULT '*' AFTER id;
ALTER TABLE user_info DROP INDEX uk_user_info_mobile;
ALTER TABLE user_info DROP INDEX uk_user_info_username;
ALTER TABLE user_info ADD UNIQUE KEY uk_user_info_scope_mobile (account_scope, mobile);
ALTER TABLE user_info ADD UNIQUE KEY uk_user_info_scope_username (account_scope, username);

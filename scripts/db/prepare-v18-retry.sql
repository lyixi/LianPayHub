-- MySQL 8.0. Run on a verified backup copy first.
-- This handles V18 failing on a missing legacy user_info index after both ADD COLUMN statements.
-- Stop application instances that write to the target database before running.
-- Use the mysql client without --force. Only the failed V18 history entry is removed.

DELIMITER //
DROP PROCEDURE IF EXISTS lyixi_prepare_failed_v18_retry//
CREATE PROCEDURE lyixi_prepare_failed_v18_retry()
BEGIN
  DECLARE failed_count INT;
  DECLARE failed_rank INT;
  DECLARE mobile_indexes INT;
  DECLARE username_indexes INT;
  DECLARE mobile_index VARCHAR(64);
  DECLARE username_index VARCHAR(64);
  DECLARE mobile_ddl VARCHAR(180);
  DECLARE username_ddl VARCHAR(180);
  DECLARE redundant_index VARCHAR(64);

  SELECT COUNT(*), MAX(installed_rank) INTO failed_count, failed_rank
  FROM flyway_schema_history
  WHERE version = '18' AND script = 'V18__app_account_scope.sql' AND type = 'SQL' AND success = 0;

  IF failed_count <> 1
      OR EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '18' AND success = 1)
      OR EXISTS (SELECT 1 FROM flyway_schema_history WHERE installed_rank > failed_rank)
      OR EXISTS (SELECT 1 FROM flyway_schema_history WHERE success = 0 AND installed_rank <> failed_rank)
      OR NOT EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '17' AND success = 1) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Expected V17 to be applied and V18 to be the last failed migration.';
  END IF;

  IF NOT EXISTS (
      SELECT 1 FROM information_schema.columns
      WHERE table_schema = DATABASE() AND table_name = 'user_info' AND column_name = 'account_scope'
        AND column_type = 'varchar(80)' AND is_nullable = 'NO'
    ) OR NOT EXISTS (
      SELECT 1 FROM information_schema.columns
      WHERE table_schema = DATABASE() AND table_name = 'app_info' AND column_name = 'single_app_account'
        AND column_type = 'bit(1)' AND is_nullable = 'NO'
    ) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'The two columns do not match the expected partial V18 schema.';
  END IF;

  IF EXISTS (SELECT 1 FROM user_info WHERE account_scope <> '*')
      OR EXISTS (SELECT 1 FROM app_info WHERE single_app_account <> b'0')
      OR EXISTS (
        SELECT 1 FROM information_schema.statistics
        WHERE table_schema = DATABASE() AND (
          (table_name = 'user_info' AND (column_name = 'account_scope'
            OR index_name IN ('uk_user_info_scope_mobile', 'uk_user_info_scope_username')))
          OR (table_name = 'app_info' AND column_name = 'single_app_account')
        )
      ) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Account scopes are already in use or indexed. Keep them and review this database separately.';
  END IF;

  IF EXISTS (SELECT 1 FROM user_info WHERE mobile IS NOT NULL GROUP BY mobile HAVING COUNT(*) > 1)
      OR EXISTS (SELECT 1 FROM user_info WHERE username IS NOT NULL GROUP BY username HAVING COUNT(*) > 1) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Duplicate global mobiles or usernames exist. Review account data before retrying.';
  END IF;

  SELECT COALESCE(SUM(indexed_column = 'mobile'), 0),
         COALESCE(MAX(IF(indexed_column = 'mobile' AND index_name = 'uk_user_info_mobile', index_name, NULL)),
                  MIN(IF(indexed_column = 'mobile', index_name, NULL))),
         COALESCE(SUM(indexed_column = 'username'), 0),
         COALESCE(MAX(IF(indexed_column = 'username' AND index_name = 'uk_user_info_username', index_name, NULL)),
                  MIN(IF(indexed_column = 'username', index_name, NULL)))
    INTO mobile_indexes, mobile_index, username_indexes, username_index
  FROM (
    SELECT index_name, MAX(column_name) AS indexed_column
    FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'user_info'
    GROUP BY index_name
    HAVING COUNT(*) = 1 AND MAX(non_unique) = 0 AND MAX(sub_part) IS NULL
      AND MAX(column_name) IN ('mobile', 'username')
  ) AS global_unique_indexes;

  IF EXISTS (
        SELECT 1 FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name = 'user_info'
          AND ((index_name = 'uk_user_info_mobile' AND NOT (BINARY mobile_index <=> BINARY index_name))
            OR (index_name = 'uk_user_info_username' AND NOT (BINARY username_index <=> BINARY index_name)))
      ) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'A V18 legacy index name is used by an incompatible index. Inspect SHOW INDEX FROM user_info.';
  END IF;

  WHILE mobile_indexes > 1 DO
    SELECT index_name INTO redundant_index
    FROM (
      SELECT index_name, MAX(column_name) AS indexed_column
      FROM information_schema.statistics
      WHERE table_schema = DATABASE() AND table_name = 'user_info'
      GROUP BY index_name
      HAVING COUNT(*) = 1 AND MAX(non_unique) = 0 AND MAX(sub_part) IS NULL
        AND MAX(column_name) = 'mobile'
    ) AS duplicate_mobile_indexes
    WHERE BINARY index_name <> BINARY mobile_index
    ORDER BY index_name
    LIMIT 1;
    SET @lyixi_v18_ddl = CONCAT('ALTER TABLE user_info DROP INDEX `', REPLACE(redundant_index, '`', '``'), '`');
    PREPARE lyixi_v18_statement FROM @lyixi_v18_ddl;
    EXECUTE lyixi_v18_statement;
    DEALLOCATE PREPARE lyixi_v18_statement;
    SET mobile_indexes = mobile_indexes - 1;
  END WHILE;

  WHILE username_indexes > 1 DO
    SELECT index_name INTO redundant_index
    FROM (
      SELECT index_name, MAX(column_name) AS indexed_column
      FROM information_schema.statistics
      WHERE table_schema = DATABASE() AND table_name = 'user_info'
      GROUP BY index_name
      HAVING COUNT(*) = 1 AND MAX(non_unique) = 0 AND MAX(sub_part) IS NULL
        AND MAX(column_name) = 'username'
    ) AS duplicate_username_indexes
    WHERE BINARY index_name <> BINARY username_index
    ORDER BY index_name
    LIMIT 1;
    SET @lyixi_v18_ddl = CONCAT('ALTER TABLE user_info DROP INDEX `', REPLACE(redundant_index, '`', '``'), '`');
    PREPARE lyixi_v18_statement FROM @lyixi_v18_ddl;
    EXECUTE lyixi_v18_statement;
    DEALLOCATE PREPARE lyixi_v18_statement;
    SET username_indexes = username_indexes - 1;
  END WHILE;

  SET mobile_ddl = CASE
    WHEN mobile_index IS NULL THEN ', ADD UNIQUE KEY uk_user_info_mobile (mobile)'
    WHEN mobile_index = 'uk_user_info_mobile' THEN ''
    ELSE CONCAT(', RENAME INDEX `', REPLACE(mobile_index, '`', '``'), '` TO uk_user_info_mobile')
  END;
  SET username_ddl = CASE
    WHEN username_index IS NULL THEN ', ADD UNIQUE KEY uk_user_info_username (username)'
    WHEN username_index = 'uk_user_info_username' THEN ''
    ELSE CONCAT(', RENAME INDEX `', REPLACE(username_index, '`', '``'), '` TO uk_user_info_username')
  END;

  SET @lyixi_v18_ddl = CONCAT('ALTER TABLE user_info DROP COLUMN account_scope', mobile_ddl, username_ddl);
  PREPARE lyixi_v18_statement FROM @lyixi_v18_ddl;
  EXECUTE lyixi_v18_statement;
  DEALLOCATE PREPARE lyixi_v18_statement;
  ALTER TABLE app_info DROP COLUMN single_app_account;

  DELETE FROM flyway_schema_history
  WHERE installed_rank = failed_rank AND version = '18' AND script = 'V18__app_account_scope.sql'
    AND type = 'SQL' AND success = 0;
  SELECT 'Ready to retry V18 with the original migration files.' AS next_step;
END//
DELIMITER ;
CALL lyixi_prepare_failed_v18_retry();
DROP PROCEDURE lyixi_prepare_failed_v18_retry;

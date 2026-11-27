package com.lianpayhub.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class AccountScopeSchemaMigration implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AccountScopeSchemaMigration.class);
    private final JdbcTemplate jdbc;

    public AccountScopeSchemaMigration(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!tableExists("user_info") || !tableExists("app_info")) return;
        if (!columnExists("user_info", "account_scope")) {
            jdbc.execute("ALTER TABLE user_info ADD COLUMN account_scope VARCHAR(80) NOT NULL DEFAULT '*' AFTER id");
            log.info("Added user account scope column");
        }
        if (!columnExists("app_info", "single_app_account")) {
            jdbc.execute("ALTER TABLE app_info ADD COLUMN single_app_account BIT NOT NULL DEFAULT b'0'");
            log.info("Added APP single account setting");
        }
        dropGlobalUniqueIndexes();
        ensureIndex("uk_user_info_scope_mobile", "ALTER TABLE user_info ADD UNIQUE KEY uk_user_info_scope_mobile (account_scope,mobile)");
        ensureIndex("uk_user_info_scope_username", "ALTER TABLE user_info ADD UNIQUE KEY uk_user_info_scope_username (account_scope,username)");
        jdbc.update("UPDATE user_info legacy LEFT JOIN user_info global_user " +
                "ON global_user.account_scope='*' AND global_user.mobile=legacy.mobile " +
                "SET legacy.account_scope='*' WHERE legacy.account_scope='' AND global_user.id IS NULL");
    }

    private boolean tableExists(String table) {
        return count("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name=?", table) > 0;
    }

    private boolean columnExists(String table, String column) {
        return count("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name=? AND column_name=?", table, column) > 0;
    }

    private boolean indexExists(String index) {
        return count("SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='user_info' AND index_name=?", index) > 0;
    }

    private void dropGlobalUniqueIndexes() {
        java.util.List<String> indexes = jdbc.queryForList(
                "SELECT index_name FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='user_info' AND non_unique=0 GROUP BY index_name HAVING COUNT(*)=1 AND MAX(column_name) IN ('mobile','username')",
                String.class);
        for (String index : indexes) {
            if (!index.matches("[A-Za-z0-9_]+")) continue;
            jdbc.execute("ALTER TABLE user_info DROP INDEX " + index);
            log.info("Dropped global user uniqueness index {}", index);
        }
    }

    private void ensureIndex(String name, String ddl) {
        if (!indexExists(name)) {
            jdbc.execute(ddl);
            log.info("Created scoped user uniqueness index {}", name);
        }
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }
}

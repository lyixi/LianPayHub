package db.migration;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

public class V24__complete_production_schema extends BaseJavaMigration {
    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        addColumnIfMissing(connection, "app_info", "enable_user_ai_key", "BIT NOT NULL DEFAULT b'0'");
        addColumnIfMissing(connection, "app_info", "default_ai_quota_units", "BIGINT NOT NULL DEFAULT 0");
        addColumnIfMissing(connection, "app_info", "default_ai_provider_code", "VARCHAR(64) NULL");
        addColumnIfMissing(connection, "app_info", "default_ai_group_id", "VARCHAR(128) NULL");
        addColumnIfMissing(connection, "app_info", "default_ai_daily_limit", "BIGINT NOT NULL DEFAULT 0");
        addColumnIfMissing(connection, "device_info", "blacklisted_previous_bind_status", "VARCHAR(32) NULL");
        widenToLongText(connection, "user_config", "content_text");
        addIndexIfMissing(connection, "ai_provider_config", "idx_ai_provider_code", "provider_code", false);
        addIndexIfMissing(connection, "app_ai_provider_setting", "idx_app_ai_provider_app", "app_id", false);
        addIndexIfMissing(connection, "app_ai_provider_setting", "uk_app_ai_provider_instance",
                "app_id,ai_provider_config_id", true);

        execute(connection, "CREATE TABLE IF NOT EXISTS product_info ("
                + "id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, app_id VARCHAR(64) NOT NULL,"
                + "product_code VARCHAR(64) NOT NULL, product_name VARCHAR(128) NOT NULL,"
                + "product_type VARCHAR(32) NOT NULL, fulfillment_type VARCHAR(32) NOT NULL,"
                + "description VARCHAR(512) NULL, benefits_text VARCHAR(2000) NULL,"
                + "sort_order INT NOT NULL DEFAULT 0, status VARCHAR(32) NOT NULL,"
                + "created_at DATETIME NOT NULL, updated_at DATETIME NOT NULL,"
                + "UNIQUE KEY uk_product_info_app_code (app_id,product_code),"
                + "KEY idx_product_info_app (app_id)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        execute(connection, "CREATE TABLE IF NOT EXISTS product_plan ("
                + "id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, product_id BIGINT NOT NULL,"
                + "app_id VARCHAR(64) NOT NULL, plan_code VARCHAR(64) NOT NULL,"
                + "plan_name VARCHAR(128) NOT NULL, price_cents INT NOT NULL,"
                + "original_price_cents INT NULL, duration_days INT NULL, credit_amount INT NULL,"
                + "badge_text VARCHAR(64) NULL, benefits_text VARCHAR(2000) NULL,"
                + "sort_order INT NOT NULL DEFAULT 0, legacy_package_id BIGINT NULL,"
                + "status VARCHAR(32) NOT NULL, created_at DATETIME NOT NULL, updated_at DATETIME NOT NULL,"
                + "UNIQUE KEY uk_product_plan_product_code (product_id,plan_code),"
                + "KEY idx_product_plan_app (app_id), KEY idx_product_plan_product (product_id)"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        execute(connection, "CREATE TABLE IF NOT EXISTS purchase_page_config ("
                + "id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, app_id VARCHAR(64) NOT NULL,"
                + "page_slug VARCHAR(128) NOT NULL, title VARCHAR(128) NOT NULL,"
                + "subtitle VARCHAR(512) NULL, layout_type VARCHAR(32) NOT NULL,"
                + "theme_json LONGTEXT NULL, content_json LONGTEXT NULL,"
                + "default_product_code VARCHAR(64) NULL, default_plan_code VARCHAR(64) NULL,"
                + "default_pay_channel VARCHAR(32) NULL, status VARCHAR(32) NOT NULL,"
                + "created_at DATETIME NOT NULL, updated_at DATETIME NOT NULL,"
                + "UNIQUE KEY uk_purchase_page_slug (page_slug), KEY idx_purchase_page_app (app_id)"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
    }

    private void addColumnIfMissing(Connection connection, String table, String column, String definition)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema=DATABASE() AND table_name=? AND column_name=?")) {
            statement.setString(1, table);
            statement.setString(2, column);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                if (result.getInt(1) > 0) return;
            }
        }
        execute(connection, "ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
    }

    private void addIndexIfMissing(Connection connection, String table, String index, String columns, boolean unique)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM information_schema.statistics "
                        + "WHERE table_schema=DATABASE() AND table_name=? AND index_name=?")) {
            statement.setString(1, table);
            statement.setString(2, index);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                if (result.getInt(1) > 0) return;
            }
        }
        execute(connection, "ALTER TABLE " + table + " ADD " + (unique ? "UNIQUE " : "")
                + "INDEX " + index + " (" + columns + ")");
    }

    private void widenToLongText(Connection connection, String table, String column) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT data_type FROM information_schema.columns "
                        + "WHERE table_schema=DATABASE() AND table_name=? AND column_name=?")) {
            statement.setString(1, table);
            statement.setString(2, column);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next() || "longtext".equalsIgnoreCase(result.getString(1))) return;
            }
        }
        execute(connection, "ALTER TABLE " + table + " MODIFY COLUMN " + column + " LONGTEXT NOT NULL");
    }

    private void execute(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}

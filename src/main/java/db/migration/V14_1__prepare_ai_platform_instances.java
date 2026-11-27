package db.migration;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

public class V14_1__prepare_ai_platform_instances extends BaseJavaMigration {
    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        execute(connection, "CREATE TABLE IF NOT EXISTS ai_provider_config ("
                + "id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,"
                + "provider_code VARCHAR(64) NOT NULL, display_name VARCHAR(128) NOT NULL,"
                + "base_url VARCHAR(512) NULL, console_base_url VARCHAR(512) NULL,"
                + "config_json LONGTEXT NULL, credential_json LONGTEXT NULL, enabled BIT NOT NULL,"
                + "created_at DATETIME NOT NULL, updated_at DATETIME NOT NULL"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        execute(connection, "CREATE TABLE IF NOT EXISTS app_ai_provider_setting ("
                + "id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, app_id VARCHAR(64) NOT NULL,"
                + "provider_code VARCHAR(64) NOT NULL, ai_provider_config_id BIGINT NULL,"
                + "enabled BIT NOT NULL, auto_provision_user_key BIT NOT NULL,"
                + "default_provider BIT NOT NULL DEFAULT b'0', default_quota_units BIGINT NOT NULL DEFAULT 0,"
                + "daily_limit_units BIGINT NOT NULL DEFAULT 0, key_group_id VARCHAR(128) NULL,"
                + "created_at DATETIME NOT NULL, updated_at DATETIME NOT NULL"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        addColumnIfMissing(connection, "app_ai_provider_setting", "ai_provider_config_id", "BIGINT NULL");
        addColumnIfMissing(connection, "app_ai_provider_setting", "default_provider", "BIT NOT NULL DEFAULT b'0'");
        addIndexIfMissing(connection, "ai_provider_config", "uk_ai_provider_code", "provider_code");
        addIndexIfMissing(connection, "ai_provider_config", "UK_2nj1m3j9eumu3bvpxmau09imn", "provider_code");
        addIndexIfMissing(connection, "app_ai_provider_setting", "uk_app_ai_provider", "app_id,provider_code");
    }

    private void addColumnIfMissing(Connection connection, String table, String column, String definition)
            throws SQLException {
        if (!exists(connection, "SELECT COUNT(*) FROM information_schema.columns "
                + "WHERE table_schema=DATABASE() AND table_name=? AND column_name=?", table, column))
            execute(connection, "ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
    }

    private void addIndexIfMissing(Connection connection, String table, String index, String columns)
            throws SQLException {
        if (!exists(connection, "SELECT COUNT(*) FROM information_schema.statistics "
                + "WHERE table_schema=DATABASE() AND table_name=? AND index_name=?", table, index))
            execute(connection, "ALTER TABLE " + table + " ADD INDEX " + index + " (" + columns + ")");
    }

    private boolean exists(Connection connection, String sql, String table, String name) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, table);
            statement.setString(2, name);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() && result.getInt(1) > 0;
            }
        }
    }

    private void execute(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}

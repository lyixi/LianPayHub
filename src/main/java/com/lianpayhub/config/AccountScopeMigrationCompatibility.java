package com.lianpayhub.config;

import java.util.ArrayList;
import java.util.List;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.MigrationVersion;
import org.flywaydb.core.api.callback.Callback;
import org.flywaydb.core.api.callback.Context;
import org.flywaydb.core.api.callback.Event;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.stereotype.Component;

/** Prepares equivalent legacy indexes for the published V18 script without changing its checksum. */
@Component
public class AccountScopeMigrationCompatibility implements Callback {
    private static final MigrationVersion ACCOUNT_SCOPE_VERSION = MigrationVersion.fromVersion("18");

    @Override
    public boolean supports(Event event, Context context) {
        return event == Event.BEFORE_EACH_MIGRATE
                && context.getMigrationInfo() != null
                && ACCOUNT_SCOPE_VERSION.equals(context.getMigrationInfo().getVersion());
    }

    @Override
    public boolean canHandleInTransaction(Event event, Context context) {
        return false;
    }

    @Override
    public String getCallbackName() {
        return "normalize legacy account indexes before V18";
    }

    @Override
    public void handle(Event event, Context context) {
        JdbcTemplate jdbc = new JdbcTemplate(new SingleConnectionDataSource(context.getConnection(), true));
        if (Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema = DATABASE() "
                        + "AND ((table_name = 'user_info' AND column_name = 'account_scope') "
                        + "OR (table_name = 'app_info' AND column_name = 'single_app_account')))", Boolean.class))) {
            throw new FlywayException("V18 account scope columns already exist. Verify the schema and Flyway history before retrying V18.");
        }

        List<String> changes = new ArrayList<>();
        prepareIndex(jdbc, changes, "mobile", "uk_user_info_mobile");
        prepareIndex(jdbc, changes, "username", "uk_user_info_username");
        if (!changes.isEmpty()) {
            try {
                jdbc.execute("ALTER TABLE user_info " + String.join(", ", changes));
            } catch (DuplicateKeyException exception) {
                throw new FlywayException("V18 found duplicate mobiles or usernames. Verify the account scopes before retrying.");
            }
        }
    }

    private static void prepareIndex(JdbcTemplate jdbc, List<String> changes, String column, String expectedName) {
        List<String> equivalents = jdbc.queryForList(
                "SELECT index_name FROM information_schema.statistics WHERE table_schema = DATABASE() "
                        + "AND table_name = 'user_info' GROUP BY index_name "
                        + "HAVING COUNT(*) = 1 AND MAX(non_unique) = 0 AND MAX(sub_part) IS NULL "
                        + "AND MAX(column_name) = ?",
                String.class, column);
        if (equivalents.size() > 1 || equivalents.contains("PRIMARY")) {
            throw new FlywayException("V18 found unexpected global unique indexes for user_info." + column);
        }
        if (!equivalents.isEmpty() && expectedName.equalsIgnoreCase(equivalents.get(0))) return;
        if (Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema = DATABASE() "
                        + "AND table_name = 'user_info' AND index_name = ?)", Boolean.class, expectedName))) {
            throw new FlywayException("V18 found an incompatible index named " + expectedName);
        }
        if (equivalents.isEmpty()) {
            changes.add("ADD UNIQUE INDEX " + expectedName + " (" + column + ")");
        } else {
            changes.add("RENAME INDEX `" + equivalents.get(0).replace("`", "``") + "` TO " + expectedName);
        }
    }
}

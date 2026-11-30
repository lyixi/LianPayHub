package com.lianpayhub.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class AiPointSchemaMigration implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AiPointSchemaMigration.class);
    private final JdbcTemplate jdbc;

    public AiPointSchemaMigration(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        upgrade("ai_point_account", "balance_points", "ALTER TABLE ai_point_account MODIFY COLUMN balance_points DECIMAL(24,6) NOT NULL DEFAULT 0");
        upgrade("ai_point_ledger", "delta_points", "ALTER TABLE ai_point_ledger MODIFY COLUMN delta_points DECIMAL(24,6) NOT NULL");
        upgrade("ai_point_ledger", "balance_after", "ALTER TABLE ai_point_ledger MODIFY COLUMN balance_after DECIMAL(24,6) NOT NULL");
    }

    private void upgrade(String table, String column, String ddl) {
        Integer scale = jdbc.query(
                "SELECT numeric_scale FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name=? AND column_name=?",
                rs -> rs.next() ? rs.getInt(1) : null, table, column);
        if (scale == null || scale == 6) return;
        jdbc.execute(ddl);
        log.info("Upgraded {}.{} to decimal AI points", table, column);
    }
}

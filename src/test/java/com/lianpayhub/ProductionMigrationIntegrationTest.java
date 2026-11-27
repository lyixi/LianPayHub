package com.lianpayhub;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@MySqlIntegrationTest
@SpringBootTest(properties = {"lianpayhub.test.production-migrations=true",
        "spring.main.banner-mode=off", "logging.level.root=WARN"})
class ProductionMigrationIntegrationTest {
    @Autowired private Flyway flyway;
    @Autowired private JdbcTemplate jdbc;

    @Test void freshDatabaseMigratesAndValidatesWithoutHibernateSchemaUpdate() {
        assertEquals(0, flyway.info().pending().length);
        assertEquals("decimal", jdbc.queryForObject(
                "SELECT data_type FROM information_schema.columns WHERE table_schema=DATABASE() "
                        + "AND table_name='ai_point_account' AND column_name='balance_points'", String.class));
        assertEquals(6, jdbc.queryForObject(
                "SELECT numeric_scale FROM information_schema.columns WHERE table_schema=DATABASE() "
                        + "AND table_name='ai_point_account' AND column_name='balance_points'", Integer.class));
    }
}

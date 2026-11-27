package com.lianpayhub;

import static org.junit.jupiter.api.Assertions.assertEquals;

import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@MySqlIntegrationTest
@SpringBootTest(properties = {"spring.main.banner-mode=off", "logging.level.root=WARN"})
class LegacySchemaBaselineIntegrationTest {
    @Autowired private DataSource dataSource;

    @Test void reviewedHibernateSchemaCanBeBaselinedAndMigrated() {
        Flyway flyway = Flyway.configure().dataSource(dataSource)
                .locations("classpath:db/migration")
                .baselineOnMigrate(true).baselineVersion("23")
                .ignoreIgnoredMigrations(true).load();
        flyway.migrate();
        flyway.validate();
        assertEquals(0, flyway.info().pending().length);
    }
}

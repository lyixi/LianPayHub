package com.lianpayhub;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@MySqlIntegrationTest
@SpringBootTest(properties = {"lianpayhub.test.production-migrations=true",
        "lianpayhub.test.pre-migrate-version=14", "spring.main.banner-mode=off",
        "logging.level.root=WARN"})
class ProductionMigrationUpgradeIntegrationTest {
    @Autowired private Flyway flyway;

    @Test void versionFourteenSchemaUpgradesAndValidates() {
        assertEquals(0, flyway.info().pending().length);
    }
}

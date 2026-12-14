package com.lianpayhub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.lianpayhub.service.website.WebsiteContentService;
import com.lianpayhub.web.api.OfficialWebsitePageController;
import java.util.Collections;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@MySqlIntegrationTest
@SpringBootTest(properties = {"lianpayhub.test.production-migrations=true",
        "lianpayhub.website.page-cache-enabled=true", "spring.main.banner-mode=off", "logging.level.root=WARN"})
class ProductionMigrationIntegrationTest {
    @Autowired private Flyway flyway;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private com.fasterxml.jackson.databind.ObjectMapper mapper;
    @Autowired private OfficialWebsitePageController website;
    @Autowired private WebsiteContentService websiteContent;
    @Autowired private PlatformTransactionManager transactions;

    @Test void pageCacheTracksCommittedChangesAcrossRequests() {
        String original = websiteContent.siteSettings().getSeoTitle();
        ResponseEntity<String> initial = website.home();
        assertSame(initial, website.home());
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            websiteContent.patchAutomationSite(Collections.singletonMap("seoTitle", "reverted home title"));
            status.setRollbackOnly();
        });
        assertSame(initial, website.home());
        try {
            websiteContent.patchAutomationSite(Collections.singletonMap("seoTitle", "committed home title"));
            ResponseEntity<String> updated = website.home();
            assertTrue(updated.getBody().contains("<title>committed home title</title>"));
            assertSame(updated, website.home());
        } finally {
            websiteContent.patchAutomationSite(Collections.singletonMap("seoTitle", original == null ? "" : original));
        }
    }

    @Test void freshDatabaseMigratesAndValidatesWithoutHibernateSchemaUpdate() {
        assertEquals(0, flyway.info().pending().length);
        assertEquals("longtext", jdbc.queryForObject(
                "SELECT data_type FROM information_schema.columns WHERE table_schema=DATABASE() "
                        + "AND table_name='ai_model_catalog_snapshot' AND column_name='models_json'", String.class));
        assertEquals("decimal", jdbc.queryForObject(
                "SELECT data_type FROM information_schema.columns WHERE table_schema=DATABASE() "
                        + "AND table_name='ai_point_account' AND column_name='balance_points'", String.class));
        assertEquals(6, jdbc.queryForObject(
                "SELECT numeric_scale FROM information_schema.columns WHERE table_schema=DATABASE() "
                        + "AND table_name='ai_point_account' AND column_name='balance_points'", Integer.class));
    }
    @Test void legacyManagedProviderSettingsMigrateWithoutLosingCredentialsOrProtocol() throws Exception {
        String config = "{\"apiType\":\"chat_completions\",\"defaultModel\":\"custom-model\",\"tokenPricing\":{\"pointValueCny\":0.02,\"billingMultiplier\":2,\"models\":{\"default\":{\"prompt\":999}}}}";
        for (String provider : new String[] {"moacode", "deepseek"}) {
            jdbc.update("INSERT INTO ai_provider_config (provider_code,display_name,base_url,config_json,credential_json,enabled,created_at,updated_at) VALUES (?,?,?,?,?,1,NOW(),NOW())",
                    provider, "migration-fixture-" + provider, "https://vendor.test/v1", config, "{\"apiKey\":\"keep\"}");
        }
        org.springframework.jdbc.datasource.init.ResourceDatabasePopulator migration = new org.springframework.jdbc.datasource.init.ResourceDatabasePopulator(
                new org.springframework.core.io.ClassPathResource("db/migration/V33__provider_model_catalog.sql"),
                new org.springframework.core.io.ClassPathResource("db/migration/V43__moacode_cny_point_pricing.sql"));
        migration.execute(jdbc.getDataSource());
        for (String provider : new String[] {"moacode", "deepseek"}) {
            com.fasterxml.jackson.databind.JsonNode after = mapper.readTree(jdbc.queryForObject(
                    "SELECT config_json FROM ai_provider_config WHERE display_name=?", String.class, "migration-fixture-" + provider));
            assertEquals(false, after.has("tokenPricing"));
            assertEquals("custom-model", after.path("defaultModel").asText());
            assertEquals("chat_completions", after.path("apiType").asText());
            assertEquals(2, after.path("modelPointPricing").path("billingMultiplier").asInt());
            assertEquals("moacode".equals(provider) ? 100 : 50, after.path("modelPointPricing").path("currencyToPoints").asInt());
            assertEquals("{\"apiKey\":\"keep\"}", jdbc.queryForObject("SELECT credential_json FROM ai_provider_config WHERE display_name=?", String.class, "migration-fixture-" + provider));
        }
    }

}

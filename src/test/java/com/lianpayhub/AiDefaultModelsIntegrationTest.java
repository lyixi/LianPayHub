package com.lianpayhub;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.domain.ai.*;
import com.lianpayhub.domain.app.*;
import com.lianpayhub.domain.platform.*;
import com.lianpayhub.repository.*;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

@MySqlIntegrationTest
@SpringBootTest(properties = {"logging.level.root=WARN", "spring.main.banner-mode=off"})
@AutoConfigureMockMvc
@Transactional
class AiDefaultModelsIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired AppInfoRepository apps;
    @Autowired AiProviderConfigRepository platforms;
    @Autowired AppAiProviderSettingRepository settings;
    @Autowired AiModelCatalogSnapshotRepository snapshots;
    @Autowired AppPlatformPolicyRepository policies;
    String app;
    AiProviderConfig older, primary, secondary;
    AppAiProviderSetting defaultSetting;
    static String j(String s) { return s.replace('\'', '"'); }

    @BeforeEach void setup() {
        app = "default-models-" + UUID.randomUUID().toString().substring(0, 8);
        apps.saveAndFlush(new AppInfo(app, "Default model test", "test-hash", AppType.STANDARD, true, false));
        older = platforms.saveAndFlush(new AiProviderConfig("compatible", "Older platform", null, null,
                j("{'defaultModel':'older-model','embeddingModels':['older-embedding']}"), "{}"));
        primary = managed("Default MoaCode", "default-model");
        secondary = managed("Other MoaCode", "secondary-model");
        settings.saveAndFlush(new AppAiProviderSetting(app, "compatible", older.getId(), true, false, false, 0L, 0L, null));
        defaultSetting = settings.saveAndFlush(new AppAiProviderSetting(app, "moacode", primary.getId(), true, false, true, 0L, 0L, null));
        settings.saveAndFlush(new AppAiProviderSetting(app, "moacode", secondary.getId(), true, false, false, 0L, 0L, null));
    }
    AiProviderConfig managed(String name, String model) {
        AiProviderConfig p = platforms.saveAndFlush(new AiProviderConfig("moacode", name, null, null, "{}", "{}"));
        AiModelCatalogSnapshot snapshot = new AiModelCatalogSnapshot(p.getId());
        snapshot.succeed(j("[{'id':'" + model + "','type':'chat','owned_by':'OpenAI','rates':{'currency':'USD','prompt':1.2,'completion':6}}]"));
        snapshots.saveAndFlush(snapshot); return p;
    }
    JsonNode rows(String endpoint, String extra) throws Exception {
        String text = mvc.perform(get(endpoint).param("appId", app)
                .queryParam("type", extra == null ? "chat" : extra))
                .andReturn().getResponse().getContentAsString();
        JsonNode root = mapper.readTree(text);
        return endpoint.startsWith("/api") ? root.path("data").path("data") : root.path("data");
    }
    JsonNode query(String endpoint, String field, String value) throws Exception {
        JsonNode root = mapper.readTree(mvc.perform(get(endpoint).param("appId", app).param(field, value))
                .andReturn().getResponse().getContentAsString());
        return endpoint.startsWith("/api") ? root.path("data").path("data") : root.path("data");
    }
    @Test void bothAnonymousEndpointsListOnlyDefaultInstanceAndKeepPrices() throws Exception {
        for (String endpoint : new String[] {"/api/ai/models", "/v1/models"}) {
            JsonNode models = rows(endpoint, null);
            assertTrue(models.isArray()); assertEquals(1, models.size());
            assertEquals("default-model", models.get(0).path("id").asText());
            assertEquals(primary.getId().longValue(), models.get(0).path("platformId").asLong());
            assertEquals("USD", models.get(0).path("pricing").path("currency").asText());
            assertTrue(models.get(0).path("pricing").path("inputPointsPerMillion").decimalValue().signum() > 0);
        }
    }
    @Test void explicitPlatformCanSelectAnotherInstanceOrAnotherSupplier() throws Exception {
        for (String endpoint : new String[] {"/api/ai/models", "/v1/models"}) {
            assertEquals("secondary-model", query(endpoint, "platformId", secondary.getId().toString()).get(0).path("id").asText());
            JsonNode compatible = query(endpoint, "providerCode", "compatible");
            assertEquals(2, compatible.size());
            assertEquals("default-model", query(endpoint, "providerCode", "moacode").get(0).path("id").asText());
        }
    }
    @Test void missingTypeInDefaultCatalogDoesNotFallBackToOtherPlatforms() throws Exception {
        for (String endpoint : new String[] {"/api/ai/models", "/v1/models"}) {
            assertEquals(0, rows(endpoint, "embedding").size());
            assertEquals(0, rows(endpoint, "image").size());
        }
    }
    @Test void unavailablePlatformOrUnboundPlatformNeverExposesOtherCatalogs() throws Exception {
        AiProviderConfig unrelated = managed("Unbound", "not-authorized");
        assertEquals(0, query("/api/ai/models", "platformId", unrelated.getId().toString()).size());
        policies.saveAndFlush(new AppPlatformPolicy(app, PlatformConfigCategory.AI, false, null, null, null, null));
        assertEquals(0, rows("/api/ai/models", null).size());
        assertEquals(0, rows("/v1/models", null).size());
    }
    @Test void changedDefaultIsImmediatelyReflectedByBothEndpoints() throws Exception {
        defaultSetting.update("moacode", primary.getId(), true, false, false, 0L, 0L, null);
        settings.saveAndFlush(defaultSetting);
        AppAiProviderSetting next = settings.findByAppIdAndAiProviderConfigId(app, secondary.getId()).get();
        next.update("moacode", secondary.getId(), true, false, true, 0L, 0L, null); settings.saveAndFlush(next);
        assertEquals("secondary-model", rows("/api/ai/models", null).get(0).path("id").asText());
        assertEquals("secondary-model", rows("/v1/models", null).get(0).path("id").asText());
    }
}

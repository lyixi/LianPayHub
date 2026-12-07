package com.lianpayhub;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.domain.ai.AceModelPrice;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.domain.ai.AppAiProviderSetting;
import com.lianpayhub.repository.AceModelPriceRepository;
import com.lianpayhub.repository.AiProviderConfigRepository;
import com.lianpayhub.repository.AppAiProviderSettingRepository;
import com.lianpayhub.service.ai.AiModelCatalogService;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AiModelCatalogServiceTest {
    private AppAiProviderSettingRepository settings;
    private AiProviderConfigRepository platforms;
    private AceModelPriceRepository prices;
    private AiModelCatalogService service;

    @BeforeEach void setUp() {
        settings = mock(AppAiProviderSettingRepository.class);
        platforms = mock(AiProviderConfigRepository.class);
        prices = mock(AceModelPriceRepository.class);
        service = new AiModelCatalogService(settings, platforms, prices, new ObjectMapper(), mock(com.lianpayhub.service.ai.ProviderModelCatalogService.class));
    }

    @Test void listsOnlyEnabledAppPlatformsAndConvertsAceTokenPriceToPoints() {
        AiProviderConfig ace = new AiProviderConfig("acedata", "ACE", "https://api.acedata.cloud", null,
                "{\"acePointPricing\":{\"creditToPoints\":1.5}}", "{}");
        AiProviderConfig disabled = new AiProviderConfig("acedata", "Disabled ACE", null, null, "{}", "{}");
        AppAiProviderSetting enabled = new AppAiProviderSetting("app-a", "acedata", 1L, true, false, true, 0L, 0L, null);
        AppAiProviderSetting off = new AppAiProviderSetting("app-a", "acedata", 2L, false, false, false, 0L, 0L, null);
        when(settings.findByAppIdOrderByIdAsc("app-a")).thenReturn(Arrays.asList(enabled, off));
        when(platforms.findById(1L)).thenReturn(Optional.of(ace));
        when(platforms.findById(2L)).thenReturn(Optional.of(disabled));
        when(prices.findByActiveTrueOrderByModalityAscModelNameAsc()).thenReturn(Collections.singletonList(
                new AceModelPrice("chat:model-a", "model-a", "ACE", "chat", "1M tokens", "tokens",
                        "{\"kind\":\"tokens\",\"input_credits\":10,\"output_credits\":20}")));

        List<Map<String, Object>> result = service.list("app-a", null, null);
        assertEquals(1, result.size());
        assertEquals("model-a", result.get(0).get("id"));
        Map<?, ?> pricing = (Map<?, ?>) result.get(0).get("pricing");
        assertEquals(15.0, ((java.math.BigDecimal) pricing.get("inputPointsPerMillion")).doubleValue());
        assertEquals(30.0, ((java.math.BigDecimal) pricing.get("outputPointsPerMillion")).doubleValue());
    }

    @Test void listsConfiguredModelsForOtherCompatibleProviders() {
        AiProviderConfig provider = new AiProviderConfig("compatible", "Compatible", "https://example.test/v1", null,
                "{\"defaultModel\":\"model-default\",\"models\":[\"model-a\",{\"id\":\"model-b\"}]}", "{}");
        AppAiProviderSetting setting = new AppAiProviderSetting("app-a", "compatible", 3L, true, false, true, 0L, 0L, null);
        when(settings.findByAppIdOrderByIdAsc("app-a")).thenReturn(Collections.singletonList(setting));
        when(platforms.findById(3L)).thenReturn(Optional.of(provider));

        List<Map<String, Object>> result = service.list("app-a", "compatible", null);
        assertEquals(Arrays.asList("model-a", "model-b", "model-default"), Arrays.asList(
                result.get(0).get("id"), result.get(1).get("id"), result.get(2).get("id")));
        assertEquals(Boolean.FALSE, ((Map<?, ?>) result.get(0).get("pricing")).get("available"));
    }

    @Test void marksVideoRangeAsUnresolvedVariantPrice() {
        AiProviderConfig ace = new AiProviderConfig("acedata", "ACE", null, null,
                "{\"acePointPricing\":{\"creditToPoints\":2}}", "{}");
        when(settings.findByAppIdOrderByIdAsc("app-a")).thenReturn(Collections.singletonList(
                new AppAiProviderSetting("app-a", "acedata", 1L, true, false, true, 0L, 0L, null)));
        when(platforms.findById(1L)).thenReturn(Optional.of(ace));
        when(prices.findByActiveTrueOrderByModalityAscModelNameAsc()).thenReturn(Collections.singletonList(
                new AceModelPrice("video:clip", "clip", "ACE", "video", "per second", "unit",
                        "{\"kind\":\"unit\",\"min_credits\":1.1,\"max_credits\":1.9,\"estimated\":true}")));
        Map<?, ?> pricing = (Map<?, ?>) service.list("app-a", null, null).get(0).get("pricing");
        assertEquals("estimated", pricing.get("priceType"));
        assertEquals(false, pricing.get("variantPricesAvailable"));
        assertEquals(false, pricing.get("billable"));
        assertEquals(new java.math.BigDecimal("2.2"), pricing.get("minPoints"));
        assertEquals(new java.math.BigDecimal("3.8"), pricing.get("maxPoints"));
    }

    @Test void filtersModelsByTypeAndAcceptsTextAlias() {
        AiProviderConfig ace = new AiProviderConfig("acedata", "ACE", null, null, "{}", "{}");
        when(settings.findByAppIdOrderByIdAsc("app-a")).thenReturn(Collections.singletonList(
                new AppAiProviderSetting("app-a", "acedata", 1L, true, false, true, 0L, 0L, null)));
        when(platforms.findById(1L)).thenReturn(Optional.of(ace));
        when(prices.findByActiveTrueOrderByModalityAscModelNameAsc()).thenReturn(Arrays.asList(
                new AceModelPrice("chat:writer", "writer", "ACE", "chat", "1M tokens", "tokens",
                        "{\"kind\":\"tokens\",\"input_credits\":1,\"output_credits\":1}"),
                new AceModelPrice("video:clip", "clip", "ACE", "video", "per generation", "unit",
                        "{\"kind\":\"unit\",\"min_credits\":1,\"max_credits\":1}")));

        assertEquals(2, service.list("app-a", null, null).size());
        assertEquals("writer", service.list("app-a", null, null, "text").get(0).get("id"));
        assertEquals("clip", service.list("app-a", null, null, "VIDEO").get(0).get("id"));
        assertThrows(BusinessException.class, () -> service.list("app-a", null, null, "unknown"));
    }

    @Test void discoversModelsFromOpenAiCompatibleModelsEndpoint() {
        AiProviderConfig provider = new AiProviderConfig("compatible", "Compatible", "https://example.test/v1/", null,
                "{}", "{\"apiKey\":\"test-secret\"}");
        ReflectionTestUtils.setField(provider, "id", 9L);
        AppAiProviderSetting setting = new AppAiProviderSetting("app-a", "compatible", 9L, true, false, true, 0L, 0L, null);
        when(settings.findByAppIdOrderByIdAsc("app-a")).thenReturn(Collections.singletonList(setting));
        when(platforms.findById(9L)).thenReturn(Optional.of(provider));
        MockRestServiceServer server = MockRestServiceServer.createServer((RestTemplate) ReflectionTestUtils.getField(service, "client"));
        server.expect(requestTo("https://example.test/v1/models"))
                .andRespond(withSuccess("{\"object\":\"list\",\"data\":[{\"id\":\"remote-model\",\"owned_by\":\"vendor\"}]}", MediaType.APPLICATION_JSON));

        List<Map<String, Object>> result = service.list("app-a", null, null);
        server.verify();
        assertEquals(1, result.size());
        assertEquals("remote-model", result.get(0).get("id"));
        assertEquals("compatible", result.get(0).get("provider"));
    }

    @Test void exposesApi2dInternalPointPricesInModelCatalog() {
        AiProviderConfig provider = new AiProviderConfig("api2d", "API2D 主账号", "https://openai.api2d.net/v1", null,
                "{\"defaultModel\":\"gpt-5-mini\",\"models\":[\"gpt-5-mini\"],\"tokenPricing\":{\"pointValueCny\":0.01,\"billingMultiplier\":1.5,\"models\":{\"default\":{\"prompt\":1,\"completion\":2}}}}", "{\"apiKey\":\"master\"}");
        AppAiProviderSetting setting = new AppAiProviderSetting("app-a", "api2d", 11L, true, false, true, 0L, 0L, null);
        when(settings.findByAppIdOrderByIdAsc("app-a")).thenReturn(Collections.singletonList(setting));
        when(platforms.findById(11L)).thenReturn(Optional.of(provider));

        List<Map<String, Object>> result = service.list("app-a", "api2d", null);

        assertEquals(1, result.size());
        Map<?, ?> pricing = (Map<?, ?>) result.get(0).get("pricing");
        assertEquals(Boolean.TRUE, pricing.get("available"));
        assertEquals(new java.math.BigDecimal("150.0000"), pricing.get("inputPointsPerMillion"));
        assertEquals(new java.math.BigDecimal("300.0000"), pricing.get("outputPointsPerMillion"));
    }

    @Test void marksConfiguredCompatibleEmbeddingModelsAndShowsInputOnlyPrice() {
        AiProviderConfig provider = new AiProviderConfig("compatible", "Vendor", null, null,
                "{\"embeddingModels\":[\"embed-small\"],\"tokenPricing\":{\"pointValueCny\":0.01,"
                        + "\"billingMultiplier\":1.5,\"models\":{\"default\":{\"prompt\":0.2}}}}", "{}");
        AppAiProviderSetting setting = new AppAiProviderSetting("app-a", "compatible", 21L, true, false, true, 0L, 0L, null);
        when(settings.findByAppIdOrderByIdAsc("app-a")).thenReturn(Collections.singletonList(setting));
        when(platforms.findById(21L)).thenReturn(Optional.of(provider));

        List<Map<String, Object>> result = service.list("app-a", null, null);

        assertEquals(1, result.size());
        assertEquals("embedding", result.get(0).get("type"));
        Map<?, ?> pricing = (Map<?, ?>) result.get(0).get("pricing");
        assertEquals(true, pricing.get("available"));
        assertEquals(new java.math.BigDecimal("30.0000"), pricing.get("inputPointsPerMillion"));
        assertNull(pricing.get("outputPointsPerMillion"));
    }
    @Test void adminModelSelectionWorksBeforeAppBindingAndIncludesPointPrices() {
        AiProviderConfig ace = new AiProviderConfig("acedata", "ACE", null, null, "{\"acePointPricing\":{\"creditToPoints\":1.5}}", "{}");
        ReflectionTestUtils.setField(ace, "id", 55L);
        when(platforms.findById(55L)).thenReturn(Optional.of(ace));
        when(prices.findByActiveTrueOrderByModalityAscModelNameAsc()).thenReturn(Collections.singletonList(
                new AceModelPrice("chat:choice", "choice", "vendor", "chat", "1M tokens", "tokens", "{\"kind\":\"tokens\",\"input_credits\":2,\"output_credits\":4}")));
        List<Map<String, Object>> rows = service.platformModels(55L, "text");
        assertEquals(1, rows.size());
        assertEquals("choice", rows.get(0).get("id"));
        assertEquals(0, new java.math.BigDecimal("3").compareTo((java.math.BigDecimal) ((Map<?, ?>) rows.get(0).get("pricing")).get("inputPointsPerMillion")));
        verifyNoInteractions(settings);
        assertThrows(BusinessException.class, () -> service.platformModels(999L, "chat"));
    }

}

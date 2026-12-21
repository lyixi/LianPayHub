package com.lianpayhub;

import com.fasterxml.jackson.databind.*;
import com.lianpayhub.common.config.CredentialJson;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.repository.AiProviderConfigRepository;
import com.lianpayhub.service.ai.AiProviderAdminService;
import com.lianpayhub.service.ai.AceDataBalanceService;
import com.lianpayhub.service.ai.provider.AiProviderRegistry;
import java.util.Optional;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AiProviderAdminServiceTest {
    ObjectMapper mapper = new ObjectMapper();
    AiProviderConfigRepository repository;
    AiProviderAdminService service;
    static String j(String s) { return s.replace('\'', '"'); }
    @BeforeEach void setup() {
        repository = mock(AiProviderConfigRepository.class);
        when(repository.save(any())).thenAnswer(c -> c.getArgument(0));
        service = new AiProviderAdminService(repository, mock(AiProviderRegistry.class), mapper,
                mock(AceDataBalanceService.class), new CredentialJson(mapper));
    }
    @Test void defaultsMoacodeToResponsesAndRemovesLegacyUniformTokenPrices() throws Exception {
        AiProviderConfig p = service.create("moacode", "MoaCode", "https://vendor.test/v1", null,
                j("{'customField':'keep','tokenPricing':{'models':{'default':{'prompt':999}}}}"), j("{'modelApiKey':'private'}"));
        JsonNode config = mapper.readTree(p.getConfigJson());
        assertEquals("responses", config.path("apiType").asText());
        assertEquals("keep", config.path("customField").asText());
        assertFalse(config.has("tokenPricing"));
        assertEquals(100, config.path("modelPointPricing").path("currencyToPoints").asInt());
    }
    @Test void updateRetainsKeyWhenOmittedAndSupportsExplicitChatProtocol() throws Exception {
        AiProviderConfig p = new AiProviderConfig("moacode", "MoaCode", "https://vendor.test/v1", null, "{}", j("{'apiKey':'private'}"));
        when(repository.findById(1L)).thenReturn(Optional.of(p));
        AiProviderConfig changed = service.update(1L, "New", p.getBaseUrl(), null, j("{'apiType':'chat_completions'}"), null, true);
        assertEquals("chat_completions", mapper.readTree(changed.getConfigJson()).path("apiType").asText());
        assertEquals("private", mapper.readTree(changed.getCredentialJson()).path("apiKey").asText());
    }
    @Test void updatingAceAccountTokenPreservesModelKeyAndHidesSecretsInPlatformView() throws Exception {
        String settings = j("{'balanceApplicationId':'00000000-0000-4000-8000-000000000001'}");
        AiProviderConfig original = service.create("acedata", "ACE", null, null, null, j("{'apiKey':'model-key'}"));
        when(repository.findById(1L)).thenReturn(Optional.of(original));
        AiProviderConfig updated = service.update(1L, "ACE", null, null, settings, j("{'platformToken':'account-token'}"), true);
        JsonNode credentials = mapper.readTree(updated.getCredentialJson());
        assertEquals("model-key", credentials.path("apiKey").asText());
        assertEquals("account-token", credentials.path("platformToken").asText());

        com.lianpayhub.web.admin.AdminAiPlatformController controller =
                new com.lianpayhub.web.admin.AdminAiPlatformController(service, null, null, mapper);
        JsonNode view = controller.detail(1L).getData();
        assertTrue(view.path("balanceTokenConfigured").asBoolean());
        assertFalse(view.has("credentialJson"));
        assertEquals("********", view.path("apiKeyPreview").asText());

        service.update(1L, "ACE", null, null, "{}", j("{'platformToken':null}"), true);
        assertFalse(controller.detail(1L).getData().path("balanceTokenConfigured").asBoolean());
        assertEquals("model-key", mapper.readTree(original.getCredentialJson()).path("apiKey").asText());
    }

    @Test void platformResponsesMaskLongKeysAndPartialUpdatesKeepOtherCredentials() throws Exception {
        String modelKey = "abcd-hidden-model-key-value-wxyz";
        String cookie = "session=synthetic-cookie-value";
        AiProviderConfig platform = service.create("moacode", "MoaCode", "https://vendor.test/v1", null, "{}",
                mapper.createObjectNode().put("modelApiKey", modelKey).put("usageCookie", cookie).toString());
        when(repository.findById(1L)).thenReturn(Optional.of(platform));
        when(repository.findAll()).thenReturn(java.util.Collections.singletonList(platform));
        com.lianpayhub.web.admin.AdminAiPlatformController controller =
                new com.lianpayhub.web.admin.AdminAiPlatformController(service, null, null, mapper);
        for (JsonNode view : java.util.Arrays.asList(controller.detail(1L).getData(), controller.list().getData().get(0))) {
            assertEquals("abcd********wxyz", view.path("apiKeyPreview").asText());
            assertTrue(view.path("usageCookieConfigured").asBoolean());
            assertFalse(view.has("credentialJson"));
            assertFalse(view.toString().contains(modelKey));
            assertFalse(view.toString().contains(cookie));
        }

        service.update(1L, "MoaCode", platform.getBaseUrl(), null, "{}", j("{'usageCookie':'session=new'}"), true);
        JsonNode saved = mapper.readTree(platform.getCredentialJson());
        assertEquals(modelKey, saved.path("modelApiKey").asText());
        assertEquals("session=new", saved.path("usageCookie").asText());
        service.update(1L, "MoaCode", platform.getBaseUrl(), null, "{}", j("{'modelApiKey':'new-key'}"), true);
        assertEquals("session=new", mapper.readTree(platform.getCredentialJson()).path("usageCookie").asText());
    }

    @Test void rejectsInvalidProtocolOrPointConversionBeforeSaving() {
        String key = j("{'apiKey':'key'}");
        assertThrows(BusinessException.class, () -> service.create("moacode", "m", "https://vendor.test/v1", null, j("{'apiType':'invalid'}"), key));
        assertThrows(BusinessException.class, () -> service.create("deepseek", "d", "https://api.deepseek.com/v1", null, j("{'modelPointPricing':{'currencyToPoints':0}}"), key));
        assertThrows(BusinessException.class, () -> service.create("moacode", "m", "https://vendor.test/v1", null, "{}", "{}"));
        verify(repository, never()).save(any());
    }
}

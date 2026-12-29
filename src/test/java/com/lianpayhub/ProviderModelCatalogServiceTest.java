package com.lianpayhub;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.*;
import com.lianpayhub.repository.*;
import com.lianpayhub.service.ai.*;
import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.*;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import org.springframework.util.StreamUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class ProviderModelCatalogServiceTest {
    final ObjectMapper mapper = new ObjectMapper();
    AiModelCatalogSnapshotRepository snapshots;
    AiProviderConfigRepository platforms;
    ProviderModelCatalogService service;
    MockRestServiceServer server;
    Map<Long, AiModelCatalogSnapshot> store;
    AiProviderConfig platform;
    static String j(String s) { return s.replace('\'', '"'); }
    String valid = j("{'data':{'models':[{'model_name':'gpt-test','input_token_price':'2.5',"
            + "'output_token_price':10,'cache_read_token_price':0.25,'request_price':0.01,'rate_multiplier':0.5}]}}");
    @BeforeEach void setup() {
        snapshots = mock(AiModelCatalogSnapshotRepository.class);
        platforms = mock(AiProviderConfigRepository.class); store = new HashMap<>();
        when(snapshots.findById(anyLong())).thenAnswer(c -> Optional.ofNullable(store.get(c.getArgument(0))));
        when(snapshots.saveAndFlush(any())).thenAnswer(c -> { AiModelCatalogSnapshot s = c.getArgument(0); store.put(s.getPlatformId(), s); return s; });
        service = new ProviderModelCatalogService(snapshots, platforms, mapper);
        server = MockRestServiceServer.createServer((RestTemplate) ReflectionTestUtils.getField(service, "client"));
        platform = new AiProviderConfig("moacode", "MoaCode", "https://vendor.test/v1/", null, "{}", j("{'apiKey':'private'}"));
        ReflectionTestUtils.setField(platform, "id", 1L);
        when(platforms.findById(1L)).thenReturn(Optional.of(platform));
    }
    @Test void refreshPersistsRatesAndSurvivesUpstreamFailureAndServiceRestart() {
        server.expect(requestTo("https://vendor.test/api/v1/public/models")).andRespond(withSuccess(valid, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://vendor.test/api/v1/public/models")).andRespond(withServerError().body("private-secret"));
        Map<String, Object> success = service.refresh(1L);
        assertNull(success.get("lastError"));
        assertEquals(0, service.requireRates(platform, "gpt-test").path("prompt").decimalValue().compareTo(new BigDecimal("2.5")));
        String previous = store.get(1L).getModelsJson();
        Object successAt = success.get("lastSuccessAt");
        Map<String, Object> failed = service.refresh(1L);
        assertEquals(true, failed.get("usingPreviousCatalog"));
        assertEquals(successAt, failed.get("lastSuccessAt"));
        assertEquals(previous, store.get(1L).getModelsJson());
        assertFalse(failed.get("lastError").toString().contains("private"));
        ProviderModelCatalogService restarted = new ProviderModelCatalogService(snapshots, platforms, mapper);
        assertEquals("gpt-test", restarted.models(platform).get(0).path("id").asText()); server.verify();
    }
    @Test void malformedOrEmptyPriceListNeverReplacesSuccessfulSnapshot() {
        server.expect(requestTo("https://vendor.test/api/v1/public/models")).andRespond(withSuccess(valid, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://vendor.test/api/v1/public/models")).andRespond(withSuccess(j("{'models':[]}"), MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://vendor.test/api/v1/public/models")).andRespond(withSuccess(j("{'models':[{'model_name':'bad','input_token_price':-1}]}"), MediaType.APPLICATION_JSON));
        service.refresh(1L); String original = store.get(1L).getModelsJson();
        assertEquals(true, service.refresh(1L).get("usingPreviousCatalog"));
        assertEquals(true, service.refresh(1L).get("usingPreviousCatalog"));
        assertEquals(original, store.get(1L).getModelsJson()); server.verify();
    }
    @Test void preservesFreePricesButRefusesAmbiguousChannelPrices() throws Exception {
        List<ObjectNode> rows = service.parseMoacode(mapper.readTree(j("[{'model_name':'free','input_token_price':0,'output_token_price':0}]")), "test");
        assertEquals(BigDecimal.ZERO, rows.get(0).path("rates").path("prompt").decimalValue());
        assertThrows(IllegalStateException.class, () -> service.parseMoacode(mapper.readTree(j("["
                + "{'model_name':'a','input_token_price':1,'output_token_price':1},"
                + "{'model_name':'a','input_token_price':2,'output_token_price':1}]")), "test"));
    }
    @Test void deepSeekTableKeepsActualModelColumnsCacheRatesAndTariffs() throws Exception {
        String html = StreamUtils.copyToString(new ClassPathResource("ai/deepseek-pricing-table.html").getInputStream(), StandardCharsets.UTF_8);
        Map<String, ObjectNode> rates = service.parseDeepSeek(html);
        assertEquals(new BigDecimal("1"), rates.get("deepseek-flash").path("prompt").decimalValue());
        assertEquals(new BigDecimal("4.5"), rates.get("deepseek-v4-pro").path("prompt").decimalValue());
        assertEquals(new BigDecimal("0.02"), rates.get("deepseek-flash").path("cacheHit").decimalValue());
        assertEquals(0, new BigDecimal("27.0").compareTo(rates.get("deepseek-v4-pro").path("tariffs").path("peak").path("completion").decimalValue()));
        assertEquals("lowest_published", rates.get("deepseek-flash").path("ratePolicy").asText());
        assertThrows(IllegalStateException.class, () -> service.parseDeepSeek("<table><tr><td>deepseek-broken</td></tr></table>"));
    }
    @Test void deepSeekUsesAuthenticatedModelsAndPublicOfficialCnyPriceTable() throws Exception {
        AiProviderConfig ds = new AiProviderConfig("deepseek", "DeepSeek", "https://api.deepseek.com/v1", null, "{}", j("{'modelApiKey':'key'}"));
        ReflectionTestUtils.setField(ds, "id", 2L); when(platforms.findById(2L)).thenReturn(Optional.of(ds));
        String html = StreamUtils.copyToString(new ClassPathResource("ai/deepseek-pricing-table.html").getInputStream(), StandardCharsets.UTF_8);
        server.expect(requestTo("https://api.deepseek.com/v1/models")).andExpect(header("Authorization", "Bearer key"))
                .andRespond(withSuccess(j("{'data':[{'id':'deepseek-flash'}]}"), MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api-docs.deepseek.com/zh-cn/quick_start/pricing"))
                .andRespond(withSuccess(html, MediaType.TEXT_HTML));
        assertNull(service.refresh(2L).get("lastError"));
        assertEquals("CNY", service.requireRates(ds, "deepseek-flash").path("currency").asText());
        assertTrue(service.models(platform).isEmpty()); server.verify();
    }
    @Test void schedulerDoesNotRepeatedlyFetchFreshCatalogs() {
        when(platforms.findAll()).thenReturn(Collections.singletonList(platform));
        server.expect(requestTo("https://vendor.test/api/v1/public/models")).andRespond(withSuccess(valid, MediaType.APPLICATION_JSON));
        service.refreshDue(21600000, 300000); service.refreshDue(21600000, 300000);
        assertEquals(1, service.models(platform).size()); server.verify();
    }
    @Test void realMoacodeCatalogUsesProtocolAndAccountPriorityWithoutMultiplyingPublishedRatesTwice() throws Exception {
        JsonNode prices = mapper.readTree(new ClassPathResource("ai/moacode-models.json").getInputStream()).path("models");
        JsonNode providers = mapper.readTree(new ClassPathResource("ai/moacode-providers.json").getInputStream()).path("providers");
        JsonNode visible = mapper.readTree(j("[{'id':'gpt-6.2-sol'},{'id':'gpt-5.6-terra'},{'id':'gpt-image-2'},{'id':'claude-fable-5'}]"));
        JsonNode account = mapper.readTree(j("{'is_team_member':true,'provider_priority_by_context':{'team':{'openai':[13,29,34]}}}"));
        List<ObjectNode> models = service.selectMoacode(prices, providers, visible, account, "responses", "test");
        assertEquals(2, models.size());
        assertEquals("gpt-6.2-sol", models.get(0).path("id").asText());
        assertEquals(13, models.get(0).path("upstreamProviderId").asInt());
        assertEquals(0, new BigDecimal("1.2").compareTo(models.get(0).path("rates").path("prompt").decimalValue()));
        assertEquals(34, models.get(1).path("upstreamProviderId").asInt());
        assertEquals("openai", models.get(0).path("owned_by").asText());
        assertThrows(IllegalStateException.class, () -> service.selectMoacode(prices, providers, visible, mapper.createObjectNode(), "responses", "test"));
    }

    @Test void changingProtocolCannotBillWithAStaleOtherProtocolSnapshot() throws Exception {
        JsonNode old = mapper.readTree(j("{'id':'gpt-test','apiType':'responses','rates':{'prompt':1,'completion':2}}"));
        assertTrue(service.modelUsable(platform, old));
        platform.update("MoaCode", platform.getBaseUrl(), null, j("{'apiType':'chat_completions'}"), null);
        assertFalse(service.modelUsable(platform, old));
        assertTrue(service.modelUsable(platform, mapper.readTree(j("{'id':'claude-test','apiType':'responses'}"))));
    }

    @Test void billingSelectsFirstUsableRateForTheRequestedType() {
        AiModelCatalogSnapshot snapshot = new AiModelCatalogSnapshot(1L);
        snapshot.succeed(j("[{'id':'gpt-test','type':'image','rates':{'prompt':8}},"
                + "{'id':'gpt-test','apiType':'chat_completions','rates':{'prompt':3}},"
                + "{'id':'gpt-test','apiType':'responses','rates':{'prompt':5,'currency':'USD'}},"
                + "{'id':'gpt-test','apiType':'responses','rates':{'prompt':9}}]"));
        store.put(1L, snapshot);
        JsonNode rate = service.requireRates(platform, "gpt-test");
        assertEquals(5, rate.path("prompt").asInt());
        assertEquals("CNY", rate.path("currency").asText());
        assertEquals(8, service.requireRates(platform, "gpt-test", "image").path("prompt").asInt());

        platform.update("MoaCode", platform.getBaseUrl(), null, j("{'apiType':'chat_completions'}"), null);
        assertEquals(3, service.requireRates(platform, "gpt-test").path("prompt").asInt());
        assertEquals(ErrorCode.AI_MODEL_UNAVAILABLE, assertThrows(BusinessException.class,
                () -> service.requireRates(platform, "missing")).errorCode());
    }

    @Test void aMatchingRateCannotHideACorruptCatalogTail() {
        AiModelCatalogSnapshot snapshot = new AiModelCatalogSnapshot(1L);
        store.put(1L, snapshot);
        String matching = j("[{'id':'gpt-test','rates':{'prompt':5}}");
        for (String tail : Arrays.asList("", j(", {'other': [}]}]"), ",\"\\q\"]")) {
            snapshot.succeed(matching + tail);
            assertEquals(ErrorCode.SERVER_ERROR, assertThrows(BusinessException.class,
                    () -> service.requireRates(platform, "gpt-test")).errorCode());
        }
        snapshot.succeed(matching + ",null,42,{},[]]");
        assertEquals(5, service.requireRates(platform, "gpt-test").path("prompt").asInt());
    }

    @Test void billingReadsModelIdsRegardlessOfFieldOrderAndHonorsLegacyIds() {
        AiModelCatalogSnapshot snapshot = new AiModelCatalogSnapshot(1L);
        store.put(1L, snapshot);
        snapshot.succeed(j("[{'id':'gpt-test','rates':{'prompt':1},'id':'ignored'},"
                + "{'rates':{'prompt':7},'id':'gpt-test'}, {'id':123,'rates':{'prompt':2}}]"));
        assertEquals(7, service.requireRates(platform, "gpt-test").path("prompt").asInt());
        assertEquals(2, service.requireRates(platform, "123").path("prompt").asInt());
        snapshot.succeed(j("{'legacy':{'rates':{'prompt':4},'id':'gpt-test'}}"));
        assertEquals(4, service.requireRates(platform, "gpt-test").path("prompt").asInt());
    }

    @Test void geminiSelectsGoogleRouteAndKeepsPricesAcrossGptProtocolChanges() throws Exception {
        JsonNode prices = mapper.readTree(j("[{'model_name':'gemini-4-neon','provider_id':33,'vendor':'google',"
                + "'input_token_price':2.4,'output_token_price':12,'cache_read_token_price':0.24,'rate_multiplier':1.2},"
                + "{'model_name':'gemini-image','provider_id':3,'input_token_price':2,'output_token_price':120,"
                + "'metadata':{'output_modalities':['text','image']}}]"));
        JsonNode routes = mapper.readTree(j("[{'id':33,'protocols':['google'],'allowed_models':['gemini-4-neon'],'rate_multiplier':1.2},"
                + "{'id':3,'protocols':['google'],'allowed_models':['gemini-image']}]"));
        JsonNode visible = mapper.readTree(j("[{'id':'gemini-4-neon'},{'id':'gemini-image'}]"));
        JsonNode account = mapper.readTree(j("{'is_team_member':true,'provider_priority_by_context':{'team':{'google':[3,33]}}}"));
        List<ObjectNode> models = service.selectMoacode(prices, routes, visible, account, "responses", "test");
        assertEquals(1, models.size());
        JsonNode model = models.get(0);
        assertEquals("generate_content", model.path("apiType").asText());
        assertEquals("google", model.path("owned_by").asText());
        assertEquals(33, model.path("upstreamProviderId").asInt());
        assertEquals(0, new BigDecimal("2.4").compareTo(model.path("rates").path("prompt").decimalValue()));
        assertTrue(service.modelUsable(platform, model));
        platform.update("MoaCode", platform.getBaseUrl(), null, j("{'apiType':'chat_completions'}"), null);
        assertTrue(service.modelUsable(platform, model));
        assertEquals(1, service.selectMoacode(prices, routes, visible, account, "chat_completions", "test").size());
        JsonNode denied = mapper.readTree(j("{'is_team_member':true,'provider_priority_by_context':{'team':{'openai':[13]}}}"));
        assertTrue(service.selectMoacode(prices, routes, visible, denied, "responses", "test").isEmpty());
    }
}

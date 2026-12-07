package com.lianpayhub;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.domain.ai.*;
import com.lianpayhub.repository.*;
import com.lianpayhub.service.ai.*;
import com.lianpayhub.service.ai.provider.MoacodeProviderAdapter;
import com.lianpayhub.web.api.AiChatRequest;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

@MySqlIntegrationTest
@SpringBootTest(properties = {"logging.level.root=WARN", "spring.main.banner-mode=off"})
class ManagedAiChatIntegrationTest {
    @Autowired AiProviderConfigRepository platforms;
    @Autowired AppAiProviderSettingRepository settings;
    @Autowired AiModelCatalogSnapshotRepository snapshots;
    @Autowired AiPointLedgerRepository ledgers;
    @Autowired AiPointService points;
    @Autowired AiChatIdempotencyService chats;
    @Autowired AiModelCatalogService catalog;
    @Autowired MoacodeProviderAdapter adapter;
    @Autowired ObjectMapper mapper;
    @MockBean ProviderModelCatalogScheduler scheduler;
    MockRestServiceServer server;
    AiProviderConfig platform;
    String app;
    Long user;
    static String j(String s) { return s.replace('\'', '"'); }

    @BeforeEach void setup() {
        user = Math.abs(UUID.randomUUID().getMostSignificantBits() / 2);
        app = "managed-" + UUID.randomUUID();
        platform = platforms.saveAndFlush(new AiProviderConfig("moacode", "MoaCode", "https://vendor.test/v1", null,
                j("{'apiType':'responses','defaultModel':'model-a','modelPointPricing':{'currencyToPoints':100,'billingMultiplier':1.5}}"),
                j("{'apiKey':'key'}")));
        settings.saveAndFlush(new AppAiProviderSetting(app, "moacode", platform.getId(), true, false, true, 0L, 0L, null));
        AiModelCatalogSnapshot snapshot = new AiModelCatalogSnapshot(platform.getId());
        snapshot.succeed(j("[{'id':'model-a','type':'chat','owned_by':'vendor','source':'fixture','rates':{'currency':'USD','prompt':1,'completion':2}}]"));
        snapshots.saveAndFlush(snapshot);
        points.grant(user, app, new BigDecimal("100"), "grant-" + UUID.randomUUID(), "test");
        server = MockRestServiceServer.createServer((RestTemplate) ReflectionTestUtils.getField(adapter, "restTemplate"));
    }
    AiChatRequest request() throws Exception {
        return mapper.readValue(j("{'appId':'" + app + "','platformId':" + platform.getId()
                + ",'model':'model-a','message':'Hi','stream':false}"), AiChatRequest.class);
    }
    @Test void publicCatalogAndResponsesChatUseSameRatesAndRetryChargesOnce() throws Exception {
        java.util.Map<?, ?> price = (java.util.Map<?, ?>) catalog.list(app, null, platform.getId()).get(0).get("pricing");
        assertEquals("provider_model_catalog", price.get("source"));
        assertEquals(0, new BigDecimal("150").compareTo((BigDecimal) price.get("inputPointsPerMillion")));
        server.expect(requestTo("https://vendor.test/v1/responses"))
                .andExpect(jsonPath("$.input[0].content").value("Hi"))
                .andRespond(withSuccess(j("{'id':'upstream-1','status':'completed','output':[{'type':'message','content':[{'type':'output_text','text':'OK'}]}],"
                        + "'usage':{'input_tokens':100,'output_tokens':50}}"), MediaType.APPLICATION_JSON));
        AiChatResult first = chats.chat(user, request(), "retry-key");
        AiChatResult retry = chats.chat(user, request(), "retry-key");
        assertEquals("OK", first.getContent());
        assertEquals(first.getRequestId(), retry.getRequestId());
        assertEquals("upstream-1", first.getProviderRequestId());
        assertEquals(0, new BigDecimal("0.03").compareTo((BigDecimal) first.getBilling().get("pointsCharged")));
        assertEquals(0, new BigDecimal("99.97").compareTo(points.balance(user)));
        assertTrue(ledgers.findByRequestKey(first.getRequestId()).isPresent());
        assertEquals("SUCCEEDED", chats.status(user, app, first.getRequestId()).getStatus());
        server.verify();
    }
    @Test void failureRollsBackWalletAndRetryDoesNotCallProviderAgain() throws Exception {
        server.expect(requestTo("https://vendor.test/v1/responses")).andRespond(withServerError());
        assertThrows(BusinessException.class, () -> chats.chat(user, request(), "failure-key"));
        assertThrows(BusinessException.class, () -> chats.chat(user, request(), "failure-key"));
        assertEquals(0, new BigDecimal("100").compareTo(points.balance(user)));
        String id = chats.statusByKey(user, app, "failure-key").getRequestId();
        assertFalse(ledgers.findByRequestKey(id).isPresent()); server.verify();
    }
    void geminiSnapshot() {
        AiModelCatalogSnapshot snapshot = new AiModelCatalogSnapshot(platform.getId());
        snapshot.succeed(j("[{'id':'gemini-4-neon','type':'chat','owned_by':'google','apiType':'generate_content',"
                + "'source':'fixture','rates':{'currency':'USD','prompt':1,'completion':2,'cacheHit':0.1}}]"));
        snapshots.saveAndFlush(snapshot);
    }
    AiChatRequest geminiRequest() throws Exception {
        return mapper.readValue(j("{'appId':'" + app + "','platformId':" + platform.getId()
                + ",'model':'gemini-4-neon','message':'Hi','stream':false}"), AiChatRequest.class);
    }
    @Test void geminiCacheAndThinkingUseCatalogRatesAndIdempotentWalletCharge() throws Exception {
        geminiSnapshot();
        assertEquals("gemini-4-neon", catalog.list(app, null, platform.getId()).get(0).get("id"));
        server.expect(requestTo("https://vendor.test/v1beta/models/gemini-4-neon:generateContent"))
                .andRespond(withSuccess(j("{'responseId':'gem-1','candidates':[{'finishReason':'STOP','content':{'parts':[{'text':'OK'}]}}],"
                        + "'usageMetadata':{'promptTokenCount':100,'candidatesTokenCount':20,'thoughtsTokenCount':30,'cachedContentTokenCount':40}}"), MediaType.APPLICATION_JSON));
        AiChatResult first = chats.chat(user, geminiRequest(), "gemini-retry");
        AiChatResult retry = chats.chat(user, geminiRequest(), "gemini-retry");
        // ((60 * 1 + 40 * 0.1) + (20 + 30) * 2) / 1M * 100 * 1.5
        assertEquals(0, new BigDecimal("0.0246").compareTo((BigDecimal) first.getBilling().get("pointsCharged")));
        assertEquals(0, new BigDecimal("99.9754").compareTo(points.balance(user)));
        assertEquals(first.getRequestId(), retry.getRequestId());
        assertEquals("gem-1", first.getProviderRequestId());
        assertTrue(ledgers.findByRequestKey(first.getRequestId()).isPresent()); server.verify();
    }
    @Test void geminiMissingUsageDoesNotDeductPointsOrRetryUpstream() throws Exception {
        geminiSnapshot();
        server.expect(requestTo("https://vendor.test/v1beta/models/gemini-4-neon:generateContent"))
                .andRespond(withSuccess(j("{'candidates':[{'finishReason':'STOP','content':{'parts':[{'text':'OK'}]}}]}"), MediaType.APPLICATION_JSON));
        assertThrows(BusinessException.class, () -> chats.chat(user, geminiRequest(), "gemini-fail"));
        assertThrows(BusinessException.class, () -> chats.chat(user, geminiRequest(), "gemini-fail"));
        assertEquals(0, new BigDecimal("100").compareTo(points.balance(user)));
        assertFalse(ledgers.findByRequestKey(chats.statusByKey(user, app, "gemini-fail").getRequestId()).isPresent()); server.verify();
    }
}

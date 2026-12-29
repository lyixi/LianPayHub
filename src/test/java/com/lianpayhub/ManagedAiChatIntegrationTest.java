package com.lianpayhub;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.*;
import com.lianpayhub.repository.*;
import com.lianpayhub.service.ai.*;
import com.lianpayhub.service.ai.provider.DeepSeekProviderAdapter;
import com.lianpayhub.service.ai.provider.MoacodeProviderAdapter;
import com.lianpayhub.web.api.AiChatRequest;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.*;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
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
    @Autowired DeepSeekProviderAdapter deepSeek;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;
    @MockitoBean ProviderModelCatalogScheduler scheduler;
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

    @Test void walletDebitUsesExpiryOrderAcrossPagesAndRollsBackTogether() {
        String wallet = points.walletId(app);
        LocalDateTime expires = LocalDateTime.now().plusDays(1).withNano(123456000);
        // The first sixty-five purchases share the same expiry. The smallest id
        // expires later than all of them and must retain its balance.
        points.grantPurchasedPoints(user, app, wallet, 1, 1L, expires.plusDays(1));
        for (long orderId = 2; orderId <= 66; orderId++) {
            points.grantPurchasedPoints(user, app, wallet, 1, orderId, expires);
        }
        BigDecimal debit = new BigDecimal("-64.500001");
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            points.adjust(user, app, debit, "rolled-back-purchase-debit", "test");
            status.setRollbackOnly();
        });
        assertEquals(0, points.balance(user).compareTo(new BigDecimal("166")));
        assertEquals(0, purchaseBalance(2).compareTo(BigDecimal.ONE));
        assertFalse(ledgers.findByRequestKey("rolled-back-purchase-debit").isPresent());

        points.adjust(user, app, debit, "committed-purchase-debit", "test");
        assertEquals(0, points.balance(user).compareTo(new BigDecimal("101.499999")));
        assertEquals(0, purchaseBalance(1).compareTo(BigDecimal.ONE));
        assertEquals(0, purchaseBalance(2).signum());
        assertEquals(0, purchaseBalance(65).signum());
        assertEquals(0, purchaseBalance(66).compareTo(new BigDecimal("0.499999")));
        assertEquals(64, jdbc.queryForObject(
                "select count(*) from ai_point_purchase_batch where user_id = ? and remaining_points = 0",
                Integer.class, user));
    }

    private BigDecimal purchaseBalance(long orderId) {
        return jdbc.queryForObject("select remaining_points from ai_point_purchase_batch where order_id = ?",
                BigDecimal.class, orderId);
    }

    @Test void debtFromActualUsagePreventsAConcurrentSecondUpstreamCall() throws Exception {
        points.adjust(user, app, new BigDecimal("-99.8"), "tight-wallet-fixture", "test");
        CountDownLatch firstAtProvider = new CountDownLatch(1);
        CountDownLatch allowFirstResponse = new CountDownLatch(1);
        CountDownLatch secondStarted = new CountDownLatch(1);
        ExecutorService callers = Executors.newFixedThreadPool(2);
        try {
            Future<AiChatResult> first = callers.submit(() -> points.executeTokenPricedChat(
                    user, app, platform, "model-a", "Hi", "high-usage-first", () -> {
                        firstAtProvider.countDown();
                        try {
                            if (!allowFirstResponse.await(10, TimeUnit.SECONDS)) {
                                throw new AssertionError("First provider response was never released");
                            }
                        } catch (InterruptedException ex) {
                            Thread.currentThread().interrupt();
                            throw new AssertionError(ex);
                        }
                        Map<String, Object> usage = new HashMap<>();
                        usage.put("input_tokens", 1);
                        usage.put("output_tokens", 1000);
                        return new AiChatResult("moacode", "model-a", false, "OK", "upstream-fixture", usage);
                    }));
            assertTrue(firstAtProvider.await(10, TimeUnit.SECONDS));
            Future<AiChatResult> second = callers.submit(() -> {
                secondStarted.countDown();
                return points.executeTokenPricedChat(user, app, platform, "model-a", "Hi", "high-usage-second",
                        () -> { throw new AssertionError("An ineligible request called the upstream provider"); });
            });
            assertTrue(secondStarted.await(10, TimeUnit.SECONDS));
            assertThrows(TimeoutException.class, () -> second.get(150, TimeUnit.MILLISECONDS));
            allowFirstResponse.countDown();
            assertNotNull(first.get(10, TimeUnit.SECONDS).getBilling());
            ExecutionException rejected = assertThrows(ExecutionException.class, () -> second.get(10, TimeUnit.SECONDS));
            assertEquals(ErrorCode.AI_POINTS_INSUFFICIENT, ((BusinessException) rejected.getCause()).errorCode());
            assertTrue(points.balance(user).signum() < 0);
            assertFalse(ledgers.findByRequestKey("high-usage-second").isPresent());
        } finally {
            allowFirstResponse.countDown();
            callers.shutdownNow();
        }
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
    @Test void deepseekForwardsStructuredRequestAndOnlyChargesForValidJson() throws Exception {
        AiProviderConfig deepSeekPlatform = platforms.saveAndFlush(new AiProviderConfig(
                "deepseek", "DeepSeek", "https://deepseek.test/v1", null,
                j("{'defaultModel':'deepseek-flash','modelPointPricing':{'currencyToPoints':100,'billingMultiplier':1.5}}"),
                j("{'apiKey':'test-key'}")));
        settings.saveAndFlush(new AppAiProviderSetting(app, "deepseek", deepSeekPlatform.getId(),
                true, false, false, 0L, 0L, null));
        AiModelCatalogSnapshot snapshot = new AiModelCatalogSnapshot(deepSeekPlatform.getId());
        snapshot.succeed(j("[{'id':'deepseek-flash','type':'chat','owned_by':'deepseek','source':'fixture',"
                + "'rates':{'currency':'CNY','prompt':1,'completion':2}}]"));
        snapshots.saveAndFlush(snapshot);
        MockRestServiceServer upstream = MockRestServiceServer.createServer(
                (RestTemplate) ReflectionTestUtils.getField(deepSeek, "client"));
        AiChatRequest request = mapper.readValue(j("{'appId':'" + app + "','platformId':" + deepSeekPlatform.getId()
                + ",'model':'deepseek-flash','messages':[{'role':'system','content':'Return a JSON object.'},"
                + "{'role':'user','content':'Summarize this.'}],"
                + "'max_completion_tokens':8192,'response_format':{'type':'json_object'}}"), AiChatRequest.class);
        String response = " {\n  \"ok\": true\n} ";
        com.fasterxml.jackson.databind.node.ObjectNode success = mapper.createObjectNode().put("id", "deepseek-result");
        com.fasterxml.jackson.databind.node.ObjectNode choice = success.putArray("choices").addObject().put("finish_reason", "stop");
        choice.putObject("message").put("content", response).put("reasoning_content", "not user-visible");
        success.putObject("usage").put("prompt_tokens", 100).put("completion_tokens", 50);
        upstream.expect(requestTo("https://deepseek.test/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.model").value("deepseek-flash"))
                .andExpect(jsonPath("$.messages[0].role").value("system"))
                .andExpect(jsonPath("$.messages[0].content").value("Return a JSON object."))
                .andExpect(jsonPath("$.messages[1].role").value("user"))
                .andExpect(jsonPath("$.messages[1].content").value("Summarize this."))
                .andExpect(jsonPath("$.response_format.type").value("json_object"))
                .andExpect(jsonPath("$.max_tokens").value(8192))
                .andExpect(jsonPath("$.max_completion_tokens").doesNotExist())
                .andExpect(jsonPath("$.thinking.type").value("disabled"))
                .andExpect(jsonPath("$.stream").value(false))
                .andRespond(withSuccess(success.toString(), MediaType.APPLICATION_JSON));
        choice.put("finish_reason", "length");
        choice.with("message").put("content", "{\"ok\":");
        upstream.expect(requestTo("https://deepseek.test/v1/chat/completions"))
                .andRespond(withSuccess(success.toString(), MediaType.APPLICATION_JSON));
        choice.put("finish_reason", "stop");
        choice.with("message").put("content", " \n ");
        upstream.expect(requestTo("https://deepseek.test/v1/chat/completions"))
                .andRespond(withSuccess(success.toString(), MediaType.APPLICATION_JSON));
        choice.with("message").putNull("content");
        upstream.expect(requestTo("https://deepseek.test/v1/chat/completions"))
                .andRespond(withSuccess(success.toString(), MediaType.APPLICATION_JSON));
        choice.with("message").put("content", "{\"ok\":true} extra");
        upstream.expect(requestTo("https://deepseek.test/v1/chat/completions"))
                .andRespond(withSuccess(success.toString(), MediaType.APPLICATION_JSON));
        choice.with("message").putObject("content").put("ok", true);
        upstream.expect(requestTo("https://deepseek.test/v1/chat/completions"))
                .andRespond(withSuccess(success.toString(), MediaType.APPLICATION_JSON));

        AiChatResult result = chats.chat(user, request, "deepseek-json");
        assertEquals(response, result.getContent());
        assertEquals("deepseek", result.getProviderCode());
        assertEquals(deepSeekPlatform.getId(), result.getPlatformId());
        assertEquals(result.getRequestId(), chats.chat(user, request, "deepseek-json").getRequestId());
        assertEquals(0, new BigDecimal("99.97").compareTo(points.balance(user)));

        assertDeepSeekFailure(request, "deepseek-length", AiChatOutputException.Reason.OUTPUT_TRUNCATED);
        assertDeepSeekFailure(request, "deepseek-blank", AiChatOutputException.Reason.EMPTY_CONTENT);
        assertDeepSeekFailure(request, "deepseek-null", AiChatOutputException.Reason.EMPTY_CONTENT);
        assertDeepSeekFailure(request, "deepseek-malformed", AiChatOutputException.Reason.INVALID_JSON);
        assertDeepSeekFailure(request, "deepseek-bad-shape", AiChatOutputException.Reason.UNEXPECTED_RESPONSE);
        assertEquals(0, new BigDecimal("99.97").compareTo(points.balance(user)));
        upstream.verify();
    }

    private void assertDeepSeekFailure(AiChatRequest request, String key, AiChatOutputException.Reason reason) {
        AiChatOutputException failure = assertThrows(AiChatOutputException.class, () -> chats.chat(user, request, key));
        assertEquals(1452, failure.errorCode().code());
        assertEquals(reason, failure.getReason());
        AiChatRequestStatus status = chats.statusByKey(user, app, key);
        assertEquals("FAILED", status.getStatus());
        assertEquals(status.getRequestId(), failure.getRequestId());
        assertFalse(ledgers.findByRequestKey(status.getRequestId()).isPresent());
        AiChatOutputException replay = assertThrows(AiChatOutputException.class, () -> chats.chat(user, request, key));
        assertEquals(failure.getRequestId(), replay.getRequestId());
        assertEquals(reason, replay.getReason());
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

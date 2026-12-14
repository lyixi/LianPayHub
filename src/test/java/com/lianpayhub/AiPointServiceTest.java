package com.lianpayhub;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.domain.ai.AceModelPrice;
import com.lianpayhub.domain.ai.AiPointAccount;
import com.lianpayhub.domain.ai.AiPointLedgerEntry;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.repository.AceModelPriceRepository;
import com.lianpayhub.repository.AiPointAccountRepository;
import com.lianpayhub.repository.AiPointLedgerRepository;
import com.lianpayhub.service.ai.AceDataService;
import com.lianpayhub.service.ai.AceUsagePriceService;
import com.lianpayhub.service.ai.AiPointService;
import com.lianpayhub.service.ai.AiModelSelectionService;
import com.lianpayhub.service.ai.AiChatResult;
import java.util.Collections;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AiPointServiceTest {
    private AiPointAccountRepository accounts;
    private AiPointLedgerRepository ledger;
    private AceModelPriceRepository prices;
    private AiPointService service;
    private com.lianpayhub.service.ai.ProviderModelCatalogService catalogs;
    private AiPointAccount account;
    private AiProviderConfig platform;

    @BeforeEach void setUp() {
        accounts = mock(AiPointAccountRepository.class);
        ledger = mock(AiPointLedgerRepository.class);
        prices = mock(AceModelPriceRepository.class);
        when(prices.findByActiveTrueOrderByModalityAscModelNameAsc()).thenReturn(Collections.singletonList(
                new AceModelPrice("chat:gpt-priced", "gpt-priced", "OpenAI", "chat", "1M tokens", "tokens",
                        "{\"kind\":\"tokens\",\"input_credits\":10,\"output_credits\":20}")));
        catalogs = mock(com.lianpayhub.service.ai.ProviderModelCatalogService.class);
        service = new AiPointService(accounts, ledger, new AceUsagePriceService(prices, new ObjectMapper(), mock(AceDataService.class)),
                mock(AiModelSelectionService.class), catalogs);
        account = new AiPointAccount(7L, AiPointAccountRepository.ACCOUNT_WALLET);
        account.credit(100);
        when(accounts.lockWallet(7L)).thenReturn(Optional.of(account));
        when(ledger.save(any())).thenAnswer(call -> call.getArgument(0));
        platform = new AiProviderConfig("acedata", "ACE", "https://api.acedata.cloud", null,
                "{\"acePointPricing\":{\"creditToPoints\":1.5}}", "{}");
    }

    @Test void chargesActualUsageAndReturnsRemainingBalance() {
        java.util.Map<String, Object> params = Collections.singletonMap("model", "gpt-priced");
        java.util.Map<String, Object> usage = new java.util.LinkedHashMap<String, Object>();
        usage.put("prompt_tokens", 100000); usage.put("completion_tokens", 200000);
        Object response = service.executeAce(7L, "app-a", platform, "openai-chat-completions", params,
                () -> Collections.singletonMap("usage", usage));
        assertPoints("92.5", account.getBalancePoints());
        assertTrue(((java.util.Map<?, ?>) response).containsKey("_billing"));
        verify(ledger).save(any());
    }

    @Test void settlesAceEmbeddingUsingInputTokensAndRecordsTheLedger() {
        when(prices.findByActiveTrueOrderByModalityAscModelNameAsc()).thenReturn(Collections.singletonList(
                new AceModelPrice("embedding:text-embedding-3-large", "text-embedding-3-large", "OpenAI",
                        "embedding", "1M tokens", "tokens", "{\"kind\":\"tokens\",\"input_credits\":0.182}")));
        java.util.Map<String, Object> params = new java.util.LinkedHashMap<String, Object>();
        params.put("model", "text-embedding-3-large");
        params.put("input", "test text");
        java.util.Map<String, Object> response = new java.util.LinkedHashMap<String, Object>();
        response.put("usage", Collections.singletonMap("prompt_tokens", 100000));
        response.put("data", Collections.singletonList(Collections.singletonMap("embedding", java.util.Arrays.asList(0.1, 0.2))));

        Object result = service.executeAce(7L, "app-a", platform, "openai-embeddings", params,
                "embedding-request", () -> response);

        assertPoints("99.9727", account.getBalancePoints());
        assertPoints("0.0273", (BigDecimal) ((java.util.Map<?, ?>) ((java.util.Map<?, ?>) result).get("_billing")).get("pointsCharged"));
        verify(ledger).save(argThat(entry -> "embedding-request".equals(entry.getRequestKey())
                && "openai-embeddings".equals(entry.getOperationId())
                && entry.getDeltaPoints().compareTo(new BigDecimal("-0.0273")) == 0));
    }

    @Test void refusesBeforeCallingProviderWhenEstimatedBalanceIsTooLow() {
        AiPointAccount poor = new AiPointAccount(7L, "app-a");
        when(accounts.lockWallet(7L)).thenReturn(Optional.of(poor));
        AtomicBoolean invoked = new AtomicBoolean(false);
        assertThrows(com.lianpayhub.common.error.BusinessException.class, () -> service.executeAce(
                7L, "app-a", platform, "openai-chat-completions", Collections.singletonMap("model", "gpt-priced"),
                () -> { invoked.set(true); return Collections.emptyMap(); }));
        assertFalse(invoked.get());
        verify(ledger, never()).save(any());
    }

    @Test void usesTheSameWalletWhenTheRequestComesFromAnotherApp() {
        java.util.Map<String, Object> usage = new java.util.LinkedHashMap<String, Object>();
        usage.put("prompt_tokens", 100000); usage.put("completion_tokens", 200000);
        service.executeAce(7L, "app-b", platform, "openai-chat-completions",
                Collections.singletonMap("model", "gpt-priced"),
                () -> Collections.singletonMap("usage", usage));
        assertPoints("92.5", account.getBalancePoints());
        verify(accounts).lockWallet(7L);
    }

    @Test void chargesApi2dMainAccountUsageToInternalPointsLedger() {
        AiProviderConfig api2d = new AiProviderConfig("api2d", "API2D", "https://openai.api2d.net/v1", null,
                "{\"tokenPricing\":{\"pointValueCny\":0.01,\"billingMultiplier\":1.5,\"models\":{\"default\":{\"prompt\":1,\"completion\":2}}}}", "{\"apiKey\":\"master-key\"}");
        java.util.Map<String, Object> usage = new java.util.LinkedHashMap<String, Object>();
        usage.put("prompt_tokens", 100000);
        usage.put("completion_tokens", 200000);
        AiChatResult upstream = new AiChatResult("api2d", "model-a", false, "answer", "provider-request", usage);

        AiChatResult result = service.executeTokenPricedChat(7L, "app-a", api2d, "model-a", "question", "request-123", () -> upstream);

        assertPoints("25", account.getBalancePoints());
        assertPoints("75", (BigDecimal) result.getBilling().get("pointsCharged"));
        assertEquals("request-123", result.getRequestId());
        assertEquals("provider-request", result.getProviderRequestId());
        verify(ledger).save(argThat(entry -> "request-123".equals(entry.getRequestKey())
                && "api2d-chat".equals(entry.getOperationId())
                && entry.getDeltaPoints().compareTo(new BigDecimal("-75")) == 0));
    }

    private AiProviderConfig managedPlatform() throws Exception {
        AiProviderConfig p = new AiProviderConfig("moacode", "MoaCode", "https://vendor.test/v1", null, "{}", "{}");
        when(catalogs.requireRates(p, "model-a")).thenReturn(new ObjectMapper().readTree(
                "{\"prompt\":1,\"completion\":2,\"cacheHit\":0.1,\"cacheWrite\":0.5,\"requestCost\":0.001}"));
        when(catalogs.pointConfig(p)).thenReturn(new ObjectMapper().readTree(
                "{\"currencyToPoints\":100,\"billingMultiplier\":1.5}"));
        return p;
    }

    @Test void managedResponsesBillingUsesCacheReadWriteAndRequestPrice() throws Exception {
        AiProviderConfig p = managedPlatform();
        java.util.Map<String, Object> usage = new java.util.LinkedHashMap<>();
        usage.put("input_tokens", 100000); usage.put("output_tokens", 10000);
        usage.put("input_tokens_details", Collections.singletonMap("cached_tokens", 60000));
        usage.put("cache_creation_input_tokens", 10000);
        AiChatResult upstream = new AiChatResult("moacode", "model-a", false, "answer", "upstream", usage);
        AiChatResult result = service.executeTokenPricedChat(7L, "app-a", p, "model-a", "question", "managed-1", () -> upstream);
        assertPoints("9.3", (BigDecimal) result.getBilling().get("pointsCharged"));
        assertPoints("90.7", account.getBalancePoints());
        assertEquals("managed-1", result.getRequestId());
        assertEquals("upstream", result.getProviderRequestId());
        verify(ledger).save(argThat(entry -> "managed-1".equals(entry.getRequestKey())
                && entry.getDeltaPoints().compareTo(new BigDecimal("-9.3")) == 0));
    }

    @Test void managedChatWithoutMeteringNeverEstimatesACharge() throws Exception {
        AiProviderConfig p = managedPlatform();
        AiChatResult upstream = new AiChatResult("moacode", "model-a", false, "answer", "upstream");
        assertThrows(com.lianpayhub.common.error.BusinessException.class, () -> service.executeTokenPricedChat(
                7L, "app-a", p, "model-a", "question", "missing-usage", () -> upstream));
        assertPoints("100", account.getBalancePoints()); verify(ledger, never()).save(any());
    }

    @Test void upstreamFailureNeverDeductsManagedPoints() throws Exception {
        AiProviderConfig p = managedPlatform();
        assertThrows(IllegalStateException.class, () -> service.executeTokenPricedChat(
                7L, "app-a", p, "model-a", "question", "failed", () -> { throw new IllegalStateException("timeout"); }));
        assertPoints("100", account.getBalancePoints()); verify(ledger, never()).save(any());
    }

    @Test void adminCanIncreaseAndDecreasePointsWithLedgerEntries() {
        assertPoints("100.125", service.adjust(7L, "app-a", new BigDecimal("0.125"), "adjust-1", "补偿"));
        assertPoints("100.025", service.adjust(7L, "app-a", new BigDecimal("-0.1"), "adjust-2", "人工扣减"));
        verify(ledger, times(2)).save(any());
    }

    @Test void grantRejectsReusedKeyWithDifferentDecimalAmount() {
        AiPointLedgerEntry previous = new AiPointLedgerEntry(7L, "app-a", null, "grant-key",
                "ADMIN_GRANT", null, null, null, new BigDecimal("0.125"), new BigDecimal("100.125"), "GRANT");
        when(ledger.findByRequestKey("grant-key")).thenReturn(Optional.of(previous));
        assertThrows(com.lianpayhub.common.error.BusinessException.class,
                () -> service.grant(7L, "app-a", new BigDecimal("0.5"), "grant-key", "ADMIN_GRANT"));
        verify(ledger, never()).save(any());
    }

    @Test void compatibleEmbeddingsChargeOnlyReportedInputTokens() {
        AiProviderConfig compatible = new AiProviderConfig("compatible", "Vendor", "https://vendor.test/v1", null,
                "{\"tokenPricing\":{\"pointValueCny\":0.01,\"billingMultiplier\":1.5,"
                        + "\"models\":{\"default\":{\"prompt\":1}}}}", "{}");
        java.util.Map<String, Object> response = new java.util.LinkedHashMap<String, Object>();
        response.put("usage", Collections.singletonMap("prompt_tokens", 100000));
        response.put("data", Collections.singletonList(Collections.singletonMap("embedding", java.util.Arrays.asList(0.1, 0.2))));

        java.util.Map<String, Object> result = service.executeTokenPricedEmbedding(7L, "app-a", compatible,
                "embed-small", "hello", "request-embedding", () -> response);

        assertPoints("85", account.getBalancePoints());
        assertPoints("15", (BigDecimal) ((java.util.Map<?, ?>) result.get("_billing")).get("pointsCharged"));
        verify(ledger).save(argThat(entry -> "compatible-embeddings".equals(entry.getOperationId())
                && "request-embedding".equals(entry.getRequestKey())
                && entry.getDeltaPoints().compareTo(new BigDecimal("-15")) == 0));
    }

    @Test void compatibleEmbeddingWithoutUsageDoesNotWriteLedger() {
        AiProviderConfig compatible = new AiProviderConfig("compatible", "Vendor", "https://vendor.test/v1", null,
                "{\"tokenPricing\":{\"pointValueCny\":0.01,\"billingMultiplier\":1.5,"
                        + "\"models\":{\"default\":{\"prompt\":1}}}}", "{}");
        assertThrows(com.lianpayhub.common.error.BusinessException.class,
                () -> service.executeTokenPricedEmbedding(7L, "app-a", compatible,
                        "embed-small", "hello", "request-missing-usage", Collections::emptyMap));
        assertPoints("100", account.getBalancePoints());
        verify(ledger, never()).save(any());
    }

    @Test void adminCannotDeductMoreThanAvailableBalance() {
        assertThrows(com.lianpayhub.common.error.BusinessException.class,
                () -> service.adjust(7L, "app-a", -101, "adjust-low", "误操作测试"));
        verify(ledger, never()).save(any());
    }

    @Test void transactionPagesIncludeAllAppsForTheAccount() {
        when(ledger.findByUserIdOrderByIdDesc(eq(7L), any())).thenReturn(new PageImpl<>(Collections.emptyList()));
        assertTrue(service.transactions(7L, 2, 20).isEmpty());
        verify(ledger).findByUserIdOrderByIdDesc(7L, PageRequest.of(2, 20));
    }

    private void assertPoints(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }
}

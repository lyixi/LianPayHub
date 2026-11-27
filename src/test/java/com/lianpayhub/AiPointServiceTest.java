package com.lianpayhub;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.domain.ai.AceModelPrice;
import com.lianpayhub.domain.ai.AiPointAccount;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.repository.AceModelPriceRepository;
import com.lianpayhub.repository.AiPointAccountRepository;
import com.lianpayhub.repository.AiPointLedgerRepository;
import com.lianpayhub.service.ai.AceDataService;
import com.lianpayhub.service.ai.AceUsagePriceService;
import com.lianpayhub.service.ai.AiPointService;
import com.lianpayhub.service.ai.AiChatResult;
import java.util.Collections;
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
    private AiPointService service;
    private AiPointAccount account;
    private AiProviderConfig platform;

    @BeforeEach void setUp() {
        accounts = mock(AiPointAccountRepository.class);
        ledger = mock(AiPointLedgerRepository.class);
        AceModelPriceRepository prices = mock(AceModelPriceRepository.class);
        when(prices.findByActiveTrueOrderByModalityAscModelNameAsc()).thenReturn(Collections.singletonList(
                new AceModelPrice("chat:gpt-priced", "gpt-priced", "OpenAI", "chat", "1M tokens", "tokens",
                        "{\"kind\":\"tokens\",\"input_credits\":10,\"output_credits\":20}")));
        service = new AiPointService(accounts, ledger, new AceUsagePriceService(prices, new ObjectMapper(), mock(AceDataService.class)));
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
        assertEquals(92, account.getBalancePoints());
        assertTrue(((java.util.Map<?, ?>) response).containsKey("_billing"));
        verify(ledger).save(any());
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
        assertEquals(92, account.getBalancePoints());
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

        assertEquals(25, account.getBalancePoints());
        assertEquals(75L, result.getBilling().get("pointsCharged"));
        assertEquals("request-123", result.getRequestId());
        assertEquals("provider-request", result.getProviderRequestId());
        verify(ledger).save(argThat(entry -> "request-123".equals(entry.getRequestKey())
                && "api2d-chat".equals(entry.getOperationId()) && entry.getDeltaPoints() == -75));
    }

    @Test void adminCanIncreaseAndDecreasePointsWithLedgerEntries() {
        assertEquals(125, service.adjust(7L, "app-a", 25, "adjust-1", "补偿"));
        assertEquals(115, service.adjust(7L, "app-a", -10, "adjust-2", "人工扣减"));
        verify(ledger, times(2)).save(any());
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
}

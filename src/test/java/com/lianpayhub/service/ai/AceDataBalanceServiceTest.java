package com.lianpayhub.service.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.domain.ai.AiProviderConfig;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class AceDataBalanceServiceTest {
    private static final String APP_ID = "00000000-0000-4000-8000-000000000001";
    private static final String URL = "https://platform.acedata.cloud/api/v1/applications/" + APP_ID;
    private static final String CONFIG = "{\"balanceApplicationId\":\"" + APP_ID + "\"}";
    private final AceDataBalanceService service = new AceDataBalanceService(new ObjectMapper());
    private MockRestServiceServer upstream;

    @BeforeEach void bindUpstream() {
        upstream = MockRestServiceServer.bindTo((RestTemplate) ReflectionTestUtils.getField(service, "client")).build();
    }

    @Test void queriesConfiguredApplicationWithAccountTokenAndPreservesPrecision() {
        upstream.expect(requestTo(URL)).andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer account-token"))
                .andRespond(withSuccess("{\"id\":\"" + APP_ID + "\",\"remaining_amount\":-0.1234567890123456789,"
                        + "\"used_amount\":21.25,\"disabled\":true,\"allow_overdraft\":true,"
                        + "\"expired_at\":\"2026-03-05T00:00:00Z\",\"service\":{\"unit\":\"Credit\"},\"private\":\"secret\"}",
                        MediaType.APPLICATION_JSON));
        Map<String, Object> result = service.accountBalance(platform(true));
        assertEquals("-0.1234567890123456789", result.get("availableBalance"));
        assertEquals("Credit", result.get("currencyUnit"));
        Map<?, ?> summary = (Map<?, ?>) result.get("balanceSummary");
        assertEquals("21.25", summary.get("usedAmount"));
        assertEquals(true, summary.get("disabled"));
        assertEquals(true, summary.get("allowOverdraft"));
        assertEquals("2026-03-05T00:00:00Z", summary.get("expiresAt"));
        assertFalse(result.toString().contains("secret"));
        upstream.verify();
    }

    @Test void usesCreditForGlobalApplicationWithoutService() {
        upstream.expect(requestTo(URL)).andRespond(withSuccess(
                "{\"id\":\"" + APP_ID + "\",\"scope\":\"Global\",\"remaining_amount\":2.5,\"service\":null}",
                MediaType.APPLICATION_JSON));
        Map<String, Object> result = service.accountBalance(platform(true));
        assertEquals("2.5", result.get("availableBalance"));
        assertEquals("Credit", result.get("currencyUnit"));
        assertEquals("通用余额", ((Map<?, ?>) result.get("balanceSummary")).get("serviceName"));
        upstream.verify();
    }

    @Test void preservesNullQuota() {
        upstream.expect(requestTo(URL)).andRespond(withSuccess(
                "{\"id\":\"" + APP_ID + "\",\"remaining_amount\":null}", MediaType.APPLICATION_JSON));
        assertNull(service.accountBalance(platform(true)).get("availableBalance"));
        upstream.verify();
    }

    @Test void reportsPermissionErrorsWithoutLeakingUpstreamContents() {
        upstream.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.FORBIDDEN).body("account-token"));
        BusinessException failure = assertThrows(BusinessException.class, () -> service.accountBalance(platform(true)));
        assertTrue(failure.getMessage().contains("无权查看"));
        assertFalse(failure.getMessage().contains("account-token"));
        upstream.verify();
    }

    @Test void neverUsesModelKeyAsAccountToken() {
        assertThrows(BusinessException.class, () -> service.accountBalance(platform(false)));
        upstream.verify();
    }

    private AiProviderConfig platform(boolean withAccountToken) {
        String credential = withAccountToken
                ? "{\"apiKey\":\"model-key\",\"platformToken\":\"account-token\"}"
                : "{\"apiKey\":\"model-key\"}";
        return new AiProviderConfig("acedata", "ACE Data", "https://somewhere.invalid", null, CONFIG, credential);
    }
}

package com.lianpayhub;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.domain.ai.*;
import com.lianpayhub.domain.user.UserInfo;
import com.lianpayhub.repository.*;
import com.lianpayhub.service.ai.AiUsageAdminService;
import java.math.BigDecimal;
import java.util.*;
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
class AiUsageAdminIntegrationTest {
    @Autowired AiUsageAdminService service;
    @Autowired AiPointLedgerRepository ledgers;
    @Autowired AiProviderConfigRepository platforms;
    @Autowired UserInfoRepository users;
    @Autowired AiChatRequestRepository requests;
    @Autowired ObjectMapper mapper;
    @Autowired MockMvc mvc;
    Long platformId;
    String app;
    Long detailId;
    @BeforeEach void setup() {
        UserInfo user = users.saveAndFlush(new UserInfo("19900001234"));
        AiProviderConfig platform = platforms.saveAndFlush(new AiProviderConfig("moacode", "审计_%_平台", null, null, "{}", "{}"));
        platformId = platform.getId(); app = "usage-" + UUID.randomUUID();
        for (int i = 0; i < 23; i++) {
            String id = UUID.randomUUID().toString();
            AiPointLedgerEntry entry = ledgers.saveAndFlush(new AiPointLedgerEntry(user.getId(), app, platformId, id,
                    "moacode-chat", "gpt-test", null, new BigDecimal("1.5"), new BigDecimal("-0.123456"), new BigDecimal("99"), "CONSUME"));
            detailId = entry.getId();
            AiChatRequestRecord request = new AiChatRequestRecord(user.getId(), app, id, id, "hash");
            request.succeed("{\"content\":\"SECRET_PROMPT\",\"apiKey\":\"SECRET_KEY\",\"usage\":{\"prompt_tokens\":10,\"completion_tokens\":3},\"billing\":{\"costAmount\":0.001,\"costCurrency\":\"USD\",\"priceSnapshot\":{\"prompt\":1.2}}}");
            requests.saveAndFlush(request);
        }
        ledgers.saveAndFlush(new AiPointLedgerEntry(user.getId(), app, platformId, "grant-" + UUID.randomUUID(),
                "ADMIN_GRANT", null, null, null, new BigDecimal("100"), new BigDecimal("100"), "GRANT"));
    }
    @Test void paginatesConsumptionsAndKeepsExactPointTotals() throws Exception {
        Map<String, Object> first = service.list(null, platformId, app, 0, 20);
        Map<String, Object> second = service.list(null, platformId, app, 1, 20);
        assertEquals(23L, first.get("totalElements"));
        assertEquals(0, new BigDecimal("2.839488").compareTo((BigDecimal) first.get("totalPoints")));
        List<Map<String, Object>> a = (List<Map<String, Object>>) first.get("content");
        List<Map<String, Object>> b = (List<Map<String, Object>>) second.get("content");
        assertEquals(20, a.size()); assertEquals(3, b.size());
        assertNotEquals(a.get(0).get("id"), b.get(0).get("id"));
        assertEquals("审计_%_平台", a.get(0).get("platformName"));
        assertEquals("moacode", a.get(0).get("providerCode"));
        assertEquals("gpt-test", a.get(0).get("model"));
        assertFalse(mapper.writeValueAsString(first).contains("SECRET"));
        assertEquals(23L, service.list("_%_", platformId, app, 0, 20).get("totalElements"));
        assertEquals(0L, service.list("' OR 1=1 --", platformId, app, 0, 20).get("totalElements"));
    }
    @Test void detailsReturnUsageAndPriceSnapshotWithoutConversationOrCredentials() throws Exception {
        Map<String, Object> detail = service.detail(detailId);
        assertEquals(10, ((Map<?, ?>) detail.get("usage")).get("prompt_tokens"));
        assertEquals("USD", ((Map<?, ?>) detail.get("billing")).get("costCurrency"));
        assertFalse(mapper.writeValueAsString(detail).contains("SECRET"));
        assertFalse(detail.containsKey("resultJson"));
        assertThrows(BusinessException.class, () -> service.detail(Long.MAX_VALUE));
        assertThrows(BusinessException.class, () -> service.list(null, null, null, -1, 20));
        assertThrows(BusinessException.class, () -> service.list(null, null, null, 0, 101));
    }
    @Test void anonymousRequestsCannotReadUsage() throws Exception {
        int status = mvc.perform(get("/admin/ai-usage")).andReturn().getResponse().getStatus();
        assertTrue(status == 401 || status == 403);
    }

    @Test void groupsClassifiedChargesByFeatureAndMatchesWholePathSegments() {
        AiPointLedgerEntry entry = ledgers.findById(detailId).orElseThrow(AssertionError::new);
        entry.classify("jurnal/parse", "日记分析");
        ledgers.saveAndFlush(entry);
        assertEquals("日记分析", service.detail(detailId).get("featureName"));
        assertEquals(1L, service.list("日记分析", platformId, app, 0, 20).get("totalElements"));
        List<Map<String, Object>> totals = service.featureTotals(app, "jurnal");
        assertEquals(1, totals.size());
        assertEquals("jurnal/parse", totals.get(0).get("feature"));
        assertEquals(0, new BigDecimal("0.123456").compareTo((BigDecimal) totals.get(0).get("pointsCharged")));
        assertTrue(service.featureTotals(app, "jurn").isEmpty());
    }
}

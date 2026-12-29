package com.lianpayhub;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.repository.AppInfoRepository;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@MySqlIntegrationTest
@SpringBootTest(properties = {"logging.level.root=WARN", "spring.main.banner-mode=off",
        "lianpayhub.admin.default-username=admin", "lianpayhub.admin.default-password=admin123456"})
@AutoConfigureMockMvc
class AppCreationPurchaseIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired AppInfoRepository apps;

    @Test
    void createsAppAndPurchaseSettingsInOneRequest() throws Exception {
        String token = mapper.readTree(mvc.perform(post("/admin/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin123456\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("data").path("token").asText();
        String authorization = "Bearer " + token;

        JsonNode created = mapper.readTree(mvc.perform(post("/admin/api/apps")
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appId\":\"created-with-purchase\",\"appName\":\"Purchase App\","
                                + "\"appType\":\"STANDARD\",\"purchase\":{\"vip\":true,\"points\":true,"
                                + "\"sharedMembership\":true,\"independentPointWallet\":true,\"pointValidityDays\":90,"
                                + "\"pointBenefits\":{\"welcome\":12.5,\"weekly\":0},"
                                + "\"manualPaymentInstructions\":\"Contact support\","
                                + "\"supportUrl\":\"https://example.com/support\"}}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(0, created.path("code").asInt(), created.path("message").asText());
        assertFalse(created.path("data").path("appSecret").asText().isBlank());

        JsonNode options = mapper.readTree(mvc.perform(get("/admin/api/account-purchase")
                        .param("appId", "created-with-purchase").header("Authorization", authorization))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        assertTrue(options.path("vip").asBoolean());
        assertTrue(options.path("points").asBoolean());
        assertTrue(options.path("sharedMembership").asBoolean());
        assertTrue(options.path("independentPointWallet").asBoolean());
        assertEquals(90, options.path("pointValidityDays").asInt());
        assertEquals(0, options.path("pointBenefits").path("welcome").decimalValue().compareTo(new BigDecimal("12.5")));
        assertEquals(0, options.path("pointBenefits").path("weekly").decimalValue().signum());
        assertEquals("Contact support", options.path("manualPaymentInstructions").asText());
        assertEquals("https://example.com/support", options.path("supportUrl").asText());

        JsonNode invalid = mapper.readTree(mvc.perform(post("/admin/api/apps")
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appId\":\"invalid-purchase-app\",\"appName\":\"Invalid App\","
                                + "\"appType\":\"STANDARD\",\"purchase\":{\"pointValidityDays\":0}}"))
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString());
        assertEquals(ErrorCode.BAD_REQUEST.code(), invalid.path("code").asInt());
        assertTrue(invalid.path("message").asText().contains("purchase.pointValidityDays"));
        assertFalse(apps.existsByAppId("invalid-purchase-app"));
    }
}

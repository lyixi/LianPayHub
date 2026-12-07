package com.lianpayhub;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@MySqlIntegrationTest
@SpringBootTest(properties = {
        "spring.jpa.properties.hibernate.format_sql=false",
        "spring.jpa.show-sql=false",
        "spring.main.banner-mode=off",
        "spring.main.log-startup-info=false",
        "debug=false",
        "logging.level.root=WARN",
        "logging.level.org.springframework=WARN",
        "logging.level.org.hibernate=WARN",
        "logging.level.com.lianpayhub=INFO",
        "lianpayhub.security.jwt-secret=test-jwt-secret-for-app-user-token-test",
        "lianpayhub.security.sms-code-required=false",
        "lianpayhub.security.sms-code-cooldown-seconds=0",
        "lianpayhub.security.sms-debug-return-code=true",
        "lianpayhub.security.api-auth-enabled=true",
        "lianpayhub.security.api-auth-mode=secret",
        "lianpayhub.admin.default-username=admin",
        "lianpayhub.admin.default-password=admin123456"
})
@AutoConfigureMockMvc
public class AppUserTokenIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    public void decimalAiPointsShouldPersistAndAppearInClientLedger() throws Exception {
        String adminToken = adminToken();
        JsonNode app = createApp(adminToken, "decimal-points-app");
        String appSecret = text(app, "/data/appSecret");
        JsonNode login = appLogin("decimal-points-app", appSecret, "13800006666");
        long userId = longValue(login, "/data/userId");
        String token = text(login, "/data/token");

        JsonNode granted = apiOk(requestJson(post("/admin/ai-points/adjust")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":" + userId + ",\"deltaPoints\":0.125,\"reason\":\"精度测试\",\"requestKey\":\"decimal-grant-" + userId + "\"}"), 200));
        assertEquals(0, granted.at("/data/balancePoints").decimalValue().compareTo(new java.math.BigDecimal("0.125")));
        JsonNode deducted = apiOk(requestJson(post("/admin/ai-points/adjust")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":" + userId + ",\"deltaPoints\":-0.025,\"reason\":\"精度测试\",\"requestKey\":\"decimal-debit-" + userId + "\"}"), 200));
        assertEquals(0, deducted.at("/data/balancePoints").decimalValue().compareTo(new java.math.BigDecimal("0.1")));

        JsonNode points = apiOk(requestJson(get("/api/ai/points")
                .header("X-App-Id", "decimal-points-app")
                .header("X-App-Secret", appSecret)
                .header("Authorization", "Bearer " + token)
                .param("appId", "decimal-points-app"), 200));
        assertEquals(0, points.at("/data/balancePoints").decimalValue().compareTo(new java.math.BigDecimal("0.1")));
        JsonNode transactions = apiOk(requestJson(get("/api/ai/points/transactions")
                .header("X-App-Id", "decimal-points-app")
                .header("X-App-Secret", appSecret)
                .header("Authorization", "Bearer " + token)
                .param("appId", "decimal-points-app"), 200));
        assertEquals(0, transactions.at("/data/content/0/deltaPoints").decimalValue().compareTo(new java.math.BigDecimal("-0.025")));
        assertEquals(0, transactions.at("/data/content/0/balanceAfter").decimalValue().compareTo(new java.math.BigDecimal("0.1")));
    }

    @Test
    public void standardAppUserApisShouldRequireMatchingUserToken() throws Exception {
        String adminToken = adminToken();
        JsonNode appOne = createApp(adminToken, "user-token-app-one");
        JsonNode appTwo = createApp(adminToken, "user-token-app-two");
        JsonNode appSingle = createApp(adminToken, "user-token-app-single", true);
        String appOneSecret = text(appOne, "/data/appSecret");
        String appTwoSecret = text(appTwo, "/data/appSecret");
        Long packageId = createPackage(adminToken, "user-token-app-one");

        JsonNode firstLogin = appLogin("user-token-app-one", appOneSecret, "13800003333");
        Long firstUserId = longValue(firstLogin, "/data/userId");
        String firstUserToken = text(firstLogin, "/data/token");
        apiOk(requestJson(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/user/profile")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .header("Authorization", "Bearer " + firstUserToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"username\":\"globaluser\",\"nickname\":\"Global\"}"), 200));
        JsonNode nicknameOnly = apiOk(requestJson(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/user/profile")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .header("Authorization", "Bearer " + firstUserToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"nickname\":\"Updated\"}"), 200));
        assertEquals("globaluser", text(nicknameOnly, "/data/username"));
        assertCode(requestJson(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/user/profile")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .header("Authorization", "Bearer " + firstUserToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nickname\":\"" + new String(new char[129]).replace('\0', 'x') + "\"}"), 200), 400);

        JsonNode overview = apiOk(requestJson(get("/api/user/profile")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .header("Authorization", "Bearer " + firstUserToken), 200));
        assertEquals("user-token-app-one", text(overview, "/data/appId"));
        assertEquals(0L, longValue(overview, "/data/aiPoints/balancePoints"));
        assertFalse(overview.at("/data/membership/active").asBoolean());

        JsonNode points = apiOk(requestJson(get("/api/ai/points")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .header("Authorization", "Bearer " + firstUserToken)
                .param("appId", "user-token-app-one"), 200));
        assertEquals(0L, longValue(points, "/data/totalGrantedPoints"));

        JsonNode transactions = apiOk(requestJson(get("/api/ai/points/transactions")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .header("Authorization", "Bearer " + firstUserToken)
                .param("appId", "user-token-app-one"), 200));
        assertEquals(0, transactions.at("/data/totalElements").asInt());

        JsonNode models = requestJson(get("/v1/models")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .header("Authorization", "Bearer " + firstUserToken)
                .param("appId", "user-token-app-one"), 200);
        assertEquals("list", models.path("object").asText());
        assertTrue(models.path("data").isArray());

        JsonNode publicModels = apiOk(requestJson(get("/api/ai/models")
                .param("appId", "user-token-app-one"), 200));
        assertTrue(publicModels.at("/data/data").isArray());
        JsonNode publicCompatibleModels = requestJson(get("/v1/models")
                .param("appId", "user-token-app-one"), 200);
        assertEquals("list", publicCompatibleModels.path("object").asText());
        assertTrue(publicCompatibleModels.path("data").isArray());

        JsonNode secondLogin = appLogin("user-token-app-one", appOneSecret, "13800004444");
        Long secondUserId = longValue(secondLogin, "/data/userId");
        String secondUserToken = text(secondLogin, "/data/token");

        JsonNode otherAppLogin = appLogin("user-token-app-two", appTwoSecret, "13800003333");
        assertEquals(firstUserId.longValue(), longValue(otherAppLogin, "/data/userId").longValue());
        String otherAppToken = text(otherAppLogin, "/data/token");

        String singleAppSecret = text(appSingle, "/data/appSecret");
        JsonNode isolatedLogin = appLogin("user-token-app-single", singleAppSecret, "13800003333");
        Long isolatedUserId = longValue(isolatedLogin, "/data/userId");
        assertFalse(firstUserId.equals(isolatedUserId));
        JsonNode isolatedLoginAgain = appLogin("user-token-app-single", singleAppSecret, "13800003333");
        assertEquals(isolatedUserId, longValue(isolatedLoginAgain, "/data/userId"));
        JsonNode isolatedUsernameLogin = appLogin("user-token-app-single", singleAppSecret, "13800005555");
        Long isolatedUsernameUserId = longValue(isolatedUsernameLogin, "/data/userId");
        apiOk(requestJson(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/user/profile")
                .header("X-App-Id", "user-token-app-single")
                .header("X-App-Secret", singleAppSecret)
                .header("Authorization", "Bearer " + text(isolatedUsernameLogin, "/data/token"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"username\":\"globaluser\",\"nickname\":\"Local\"}"), 200));
        JsonNode mergePreview = apiOk(requestJson(get("/admin/apps/" + longValue(appSingle, "/data/id") + "/account-scope/preview")
                .header("Authorization", "Bearer " + adminToken), 200));
        assertEquals(1, mergePreview.at("/data/conflicts").size());
        assertEquals(1, mergePreview.at("/data/usernameConflicts").size());
        String mergeRequest = "[{\"sourceUserId\":" + isolatedUserId + ",\"targetUserId\":" + firstUserId
                + ",\"dataPolicy\":\"APP_WINS\"},{\"sourceUserId\":" + isolatedUsernameUserId
                + ",\"replacementUsername\":\"localglobaluser\"}]";
        apiOk(requestJson(post("/admin/apps/" + longValue(appSingle, "/data/id") + "/account-scope/merge")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(mergeRequest), 200));
        JsonNode mergedLogin = appLogin("user-token-app-single", singleAppSecret, "13800003333");
        assertEquals(firstUserId, longValue(mergedLogin, "/data/userId"));
        JsonNode promotedLogin = appLogin("user-token-app-single", singleAppSecret, "13800005555");
        assertEquals(isolatedUsernameUserId, longValue(promotedLogin, "/data/userId"));

        postCode(createOrderRequest(firstUserId, packageId)
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret), 403);

        postCode(createOrderRequest(firstUserId, packageId)
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .header("Authorization", "Bearer " + secondUserToken), 403);

        postCode(createOrderRequest(firstUserId, packageId)
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .header("Authorization", "Bearer " + otherAppToken), 403);

        JsonNode order = apiOk(requestJson(createOrderRequest(firstUserId, packageId)
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .header("Authorization", "Bearer " + firstUserToken), 200));
        assertTrue(text(order, "/data/orderNo").startsWith("LFP"));

        JsonNode status = apiOk(requestJson(get("/api/member/status")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .header("Authorization", "Bearer " + firstUserToken)
                .param("appId", "user-token-app-one")
                .param("userId", String.valueOf(firstUserId)), 200));
        assertFalse(status.path("data").path("active").asBoolean());

        JsonNode wrongMemberUser = requestJson(get("/api/member/status")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .header("Authorization", "Bearer " + firstUserToken)
                .param("appId", "user-token-app-one")
                .param("userId", String.valueOf(secondUserId)), 200);
        assertCode(wrongMemberUser, 403);

        JsonNode wrongMemberApp = requestJson(get("/api/member/status")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .header("Authorization", "Bearer " + otherAppToken)
                .param("appId", "user-token-app-one")
                .param("userId", String.valueOf(firstUserId)), 200);
        assertCode(wrongMemberApp, 403);

        apiOk(requestJson(post("/api/user/password/set")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .header("Authorization", "Bearer " + firstUserToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"first-password-123\"}"), 200));
        JsonNode passwordLogin = apiOk(requestJson(post("/api/auth/password-login")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"appId\":\"user-token-app-one\",\"account\":\"13800003333\",\"password\":\"first-password-123\"}"), 200));
        String passwordToken = text(passwordLogin, "/data/accessToken");

        JsonNode sms = apiOk(requestJson(post("/api/auth/send-code")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"appId\":\"user-token-app-one\",\"mobile\":\"13800003333\"}"), 200));
        String code = text(sms, "/data/debugCode");
        apiOk(requestJson(post("/api/auth/password/reset")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"appId\":\"user-token-app-one\",\"mobile\":\"13800003333\",\"code\":\"" + code
                        + "\",\"newPassword\":\"second-password-123\"}"), 200));
        assertCode(requestJson(get("/api/user/profile")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .header("Authorization", "Bearer " + passwordToken), 401), 401);
        JsonNode resetLogin = apiOk(requestJson(post("/api/auth/password-login")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"appId\":\"user-token-app-one\",\"account\":\"13800003333\",\"password\":\"second-password-123\"}"), 200));
        String resetToken = text(resetLogin, "/data/accessToken");
        assertCode(requestJson(post("/api/user/password/change")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .header("Authorization", "Bearer " + resetToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"oldPassword\":\"wrong-password\",\"newPassword\":\"third-password-123\"}"), 200), 400);
        apiOk(requestJson(post("/api/user/password/change")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .header("Authorization", "Bearer " + resetToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"oldPassword\":\"second-password-123\",\"newPassword\":\"third-password-123\"}"), 200));
        assertCode(requestJson(get("/api/user/profile")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .header("Authorization", "Bearer " + resetToken), 401), 401);
        JsonNode changedPasswordLogin = apiOk(requestJson(post("/api/auth/password-login")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"appId\":\"user-token-app-one\",\"account\":\"13800003333\",\"password\":\"third-password-123\"}"), 200));
        String changeToken = text(changedPasswordLogin, "/data/accessToken");
        JsonNode oldMobileCode = apiOk(requestJson(post("/api/auth/send-code")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"appId\":\"user-token-app-one\",\"mobile\":\"13800003333\"}"), 200));
        JsonNode newMobileCode = apiOk(requestJson(post("/api/auth/send-code")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"appId\":\"user-token-app-one\",\"mobile\":\"13800007777\"}"), 200));
        assertCode(requestJson(post("/api/user/mobile/change")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .header("Authorization", "Bearer " + changeToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"newMobile\":\"13800007777\",\"oldCode\":\"" + text(oldMobileCode, "/data/debugCode")
                        + "\",\"newCode\":\"000000\"}"), 200), 400);
        apiOk(requestJson(post("/api/user/mobile/change")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .header("Authorization", "Bearer " + changeToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"newMobile\":\"13800007777\",\"oldCode\":\"" + text(oldMobileCode, "/data/debugCode")
                        + "\",\"newCode\":\"" + text(newMobileCode, "/data/debugCode") + "\"}"), 200));
        assertCode(requestJson(get("/api/user/profile")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .header("Authorization", "Bearer " + changeToken), 401), 401);
        apiOk(requestJson(post("/api/auth/password-login")
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"appId\":\"user-token-app-one\",\"account\":\"13800007777\",\"password\":\"third-password-123\"}"), 200));
    }

    @Test
    public void repeatedWrongPasswordsShouldLockAccount() throws Exception {
        String appId = "password-lock-app";
        String appSecret = text(createApp(adminToken(), appId), "/data/appSecret");
        String token = text(appLogin(appId, appSecret, "13800008888"), "/data/accessToken");
        apiOk(requestJson(post("/api/user/password/set")
                .header("X-App-Id", appId)
                .header("X-App-Secret", appSecret)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"correct-password-123\"}"), 200));
        for (int attempt = 0; attempt < 5; attempt++) {
            assertCode(requestJson(post("/api/auth/password-login")
                    .header("X-App-Id", appId)
                    .header("X-App-Secret", appSecret)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"appId\":\"" + appId + "\",\"account\":\"13800008888\","
                            + "\"password\":\"wrong-password\"}"), 200), 400);
        }
        assertCode(requestJson(post("/api/auth/password-login")
                .header("X-App-Id", appId)
                .header("X-App-Secret", appSecret)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"appId\":\"" + appId + "\",\"account\":\"13800008888\","
                        + "\"password\":\"correct-password-123\"}"), 200), 409);
    }

    @Test
    public void aiPointsShouldExposeAppDefaultAndAccountPreferredModel() throws Exception {
        String appId = "model-choice-app";
        String admin = adminToken();
        String secret = text(createApp(admin, appId), "/data/appSecret");
        Long firstPlatform = createCompatiblePlatform(admin, "Model provider A");
        Long secondPlatform = createCompatiblePlatform(admin, "Model provider B");
        connectModelPlatform(admin, appId, firstPlatform, true);
        connectModelPlatform(admin, appId, secondPlatform, false);
        String token = text(appLogin(appId, secret, "13800009999"), "/data/accessToken");

        JsonNode initial = apiOk(requestJson(get("/api/ai/points")
                .header("X-App-Id", appId).header("X-App-Secret", secret)
                .header("Authorization", "Bearer " + token).param("appId", appId), 200));
        assertEquals("gpt-main", text(initial, "/data/modelSelection/defaultModels/chat/model"));
        assertTrue(initial.at("/data/modelSelection/defaultModel").isMissingNode());
        assertEquals("gpt-main", text(initial, "/data/modelSelection/selectedModel"));
        assertEquals(firstPlatform.longValue(), longValue(initial, "/data/modelSelection/platformId").longValue());

        JsonNode preferred = apiOk(requestJson(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/ai/model-preference")
                .header("X-App-Id", appId).header("X-App-Secret", secret)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"model\":\"gpt-main\",\"platformId\":" + secondPlatform + "}"), 200));
        assertEquals(secondPlatform.longValue(), longValue(preferred, "/data/platformId").longValue());
        JsonNode profile = apiOk(requestJson(get("/api/user/profile")
                .header("X-App-Id", appId).header("X-App-Secret", secret)
                .header("Authorization", "Bearer " + token), 200));
        assertEquals(secondPlatform.longValue(), longValue(profile, "/data/aiPoints/modelSelection/platformId").longValue());

        JsonNode cleared = apiOk(requestJson(delete("/api/ai/model-preference")
                .header("X-App-Id", appId).header("X-App-Secret", secret)
                .header("Authorization", "Bearer " + token), 200));
        assertEquals(firstPlatform.longValue(), longValue(cleared, "/data/platformId").longValue());
    }

    private Long createCompatiblePlatform(String adminToken, String name) throws Exception {
        String config = "{\"defaultModel\":\"gpt-main\",\"models\":[\"gpt-main\"]}";
        com.fasterxml.jackson.databind.node.ObjectNode body = objectMapper.createObjectNode();
        body.put("providerCode", "compatible");
        body.put("displayName", name);
        body.put("baseUrl", "http://127.0.0.1:1/v1");
        body.put("configJson", config);
        body.put("credentialJson", "{\"apiKey\":\"test-key\"}");
        JsonNode response = apiOk(requestJson(post("/admin/ai-platforms")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)), 200));
        return longValue(response, "/data/id");
    }

    private void connectModelPlatform(String adminToken, String appId, Long platformId, boolean isDefault) throws Exception {
        apiOk(requestJson(post("/admin/app-ai-providers")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"appId\":\"" + appId + "\",\"platformId\":" + platformId
                        + ",\"enabled\":true,\"defaultProvider\":" + isDefault
                        + ",\"defaultModel\":\"gpt-main\"}"), 200));
    }

    private MockHttpServletRequestBuilder createOrderRequest(Long userId, Long packageId) {
        return post("/api/payment/create-order")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"appId\":\"user-token-app-one\",\"userId\":" + userId
                        + ",\"packageId\":" + packageId + ",\"payChannel\":\"WECHAT\"}");
    }

    private String adminToken() throws Exception {
        JsonNode response = apiOk(requestJson(post("/admin/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"admin\",\"password\":\"admin123456\"}"), 200));
        return text(response, "/data/token");
    }

    private JsonNode createApp(String token, String appId) throws Exception {
        return createApp(token, appId, false);
    }

    private JsonNode createApp(String token, String appId, boolean singleAppAccount) throws Exception {
        return apiOk(requestJson(post("/admin/apps")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"appId\":\"" + appId + "\",\"appName\":\"" + appId + "\",\"appType\":\"STANDARD\","
                        + "\"needMobileLogin\":true,\"needDeviceVip\":false,\"allowPasswordLogin\":true,\"singleAppAccount\":"
                        + singleAppAccount + "}"), 200));
    }

    private Long createPackage(String token, String appId) throws Exception {
        JsonNode response = apiOk(requestJson(post("/admin/packages")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"appId\":\"" + appId + "\",\"packageName\":\"User Token Month\",\"packageType\":\"MEMBERSHIP\","
                        + "\"priceCents\":1299,\"durationDays\":30,\"benefitsText\":\"user token\"}"), 200));
        return longValue(response, "/data/id");
    }

    private JsonNode appLogin(String appId, String appSecret, String mobile) throws Exception {
        return apiOk(requestJson(post("/api/auth/login")
                .header("X-App-Id", appId)
                .header("X-App-Secret", appSecret)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"appId\":\"" + appId + "\",\"mobile\":\"" + mobile + "\"}"), 200));
    }

    private JsonNode postCode(MockHttpServletRequestBuilder builder, int code) throws Exception {
        JsonNode response = requestJson(builder, 200);
        assertCode(response, code);
        return response;
    }

    private JsonNode requestJson(MockHttpServletRequestBuilder builder, int expectedHttpStatus) throws Exception {
        MvcResult result = mockMvc.perform(builder)
                .andExpect(status().is(expectedHttpStatus))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode apiOk(JsonNode response) {
        assertCode(response, 0);
        return response;
    }

    private void assertCode(JsonNode response, int code) {
        assertEquals(code, response.path("code").asInt(), response.toString());
    }

    private String text(JsonNode response, String pointer) {
        JsonNode node = response.at(pointer);
        assertFalse(node.isMissingNode(), "missing json path: " + pointer + " in " + response);
        return node.asText();
    }

    private Long longValue(JsonNode response, String pointer) {
        JsonNode node = response.at(pointer);
        assertFalse(node.isMissingNode(), "missing json path: " + pointer + " in " + response);
        return node.asLong();
    }
}

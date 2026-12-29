package com.lianpayhub;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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

    @Autowired
    private com.lianpayhub.repository.PaymentOrderRepository shopOrders;

    @Autowired
    private com.lianpayhub.repository.ProductInfoRepository shopProducts;

    @Autowired
    private com.lianpayhub.repository.ProductPlanRepository shopPlans;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Autowired
    private com.lianpayhub.service.payment.PaymentService paymentService;

    @Autowired
    private com.lianpayhub.service.user.ClosedAccountCleanup accountCleanup;

    @Autowired
    private com.lianpayhub.service.config.UserConfigService userConfigs;

    @Test
    public void accountClosureRequiresSmsAndRevokesAllSessions() throws Exception {
        String appId = "account-flow-app";
        String mobile = "13800008887";
        String admin = adminToken();
        String secret = text(createApp(admin, appId), "/data/appSecret");
        String loginBody = "{\"appId\":\"" + appId + "\",\"mobile\":\"" + mobile + "\"}";
        JsonNode login = appLogin(appId, secret, mobile);
        String token = text(login, "/data/accessToken");
        String refresh = text(login, "/data/refreshToken");
        long userId = longValue(login, "/data/userId");
        userConfigs.put(userId, appId, "account-test", "text/plain", "test account data");
        JsonNode profile = apiOk(requestJson(get("/api/user/profile").header("X-App-Id", appId)
                .header("X-App-Secret", secret)
                .header("Authorization", "Bearer " + token), 200));
        assertEquals("GLOBAL", text(profile, "/data/accountScope"));
        String closureCode = accountCode(appId, secret, loginBody);
        requestJson(post("/api/user/close-account").header("X-App-Id", appId).header("X-App-Secret", secret)
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content("{}"), 400);
        apiOk(requestJson(post("/api/user/close-account").header("X-App-Id", appId).header("X-App-Secret", secret)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + closureCode + "\"}"), 200));
        requestJson(get("/api/user/profile").header("X-App-Id", appId).header("X-App-Secret", secret)
                .header("Authorization", "Bearer " + token), 401);
        assertCode(requestJson(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refresh + "\"}"), 200), 1401);
        JsonNode closed = apiOk(requestJson(get("/admin/api/users/" + userId)
                .header("Authorization", "Bearer " + admin), 200));
        assertEquals("DELETED", text(closed, "/data/status"));
        assertFalse(mobile.equals(text(closed, "/data/mobile")));
        accountCleanup.purgeClosedAccounts();
        assertEquals(1, jdbc.queryForObject("select count(*) from user_info where id=? and account_data_purged_at is not null",
                Integer.class, userId));
        assertEquals(0, jdbc.queryForObject("select count(*) from user_config where user_id=?", Integer.class, userId));
        assertTrue(userId != longValue(appLogin(appId, secret, mobile), "/data/userId"));
    }

    private String accountCode(String appId, String secret, String loginBody) throws Exception {
        return text(apiOk(requestJson(post("/api/auth/send-code").header("X-App-Id", appId)
                .header("X-App-Secret", secret).contentType(MediaType.APPLICATION_JSON).content(loginBody), 200)),
                "/data/debugCode");
    }

    @Test
    public void browserShopSessionResumesOwnedOrderAndReturnsStableExpiryCode() throws Exception {
        String appId = "purchase-browser-app";
        String admin = adminToken();
        String secret = text(createApp(admin, appId), "/data/appSecret");
        JsonNode login = appLogin(appId, secret, "13800007921");
        Long userId = longValue(login, "/data/userId");
        String bearer = "Bearer " + text(login, "/data/token");
        JsonNode session = apiOk(requestJson(post("/api/purchase/session")
                .header("X-App-Id", appId).header("X-App-Secret", secret).header("Authorization", bearer)
                .contentType(MediaType.APPLICATION_JSON).content("{\"appId\":\"" + appId + "\"}"), 200));
        String url = text(session, "/data/url");
        assertTrue(url.startsWith("/account-purchase/index.html#"));
        assertEquals(900L, longValue(session, "/data/expiresIn").longValue());
        String token = url.substring(url.indexOf('#') + 1);
        String browserPath = "/public/account-purchase";
        JsonNode catalog = apiOk(requestJson(get(browserPath).header("X-Purchase-Session", token), 200));
        assertEquals(appId, text(catalog, "/data/appName"));
        assertTrue(catalog.at("/data/browserPaymentModes").isArray());
        assertTrue(catalog.at("/data/manualPaymentInstructions").isMissingNode());
        assertCode(requestJson(post(browserPath + "/orders").header("X-Purchase-Session", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"planId\":1}"), 200), 1502);
        apiOk(requestJson(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/admin/api/account-purchase")
                .header("Authorization", "Bearer " + admin).param("appId", appId).contentType(MediaType.APPLICATION_JSON)
                .content("{\"vip\":true,\"manualPaymentInstructions\":\"联系收款客服\",\"supportUrl\":\"https://example.test/support\"}"), 200));
        JsonNode configured = apiOk(requestJson(get(browserPath).header("X-Purchase-Session", token), 200));
        assertEquals("联系收款客服", text(configured, "/data/manualPaymentInstructions"));
        assertEquals("https://example.test/support", text(configured, "/data/supportUrl"));

        com.lianpayhub.domain.product.ProductInfo product = shopProducts.save(new com.lianpayhub.domain.product.ProductInfo(
                appId, "shop-vip", "会员", com.lianpayhub.domain.product.ProductType.VIP,
                com.lianpayhub.domain.product.FulfillmentType.MEMBERSHIP_DURATION, null, null, 0));
        com.lianpayhub.domain.product.ProductPlan plan = new com.lianpayhub.domain.product.ProductPlan(
                product.getId(), appId, "shop-month", "月度会员", 990, null, null, null, null, null, 0, null);
        plan.setMembershipTerms("vip", 1, 1);
        shopPlans.save(plan);
        com.lianpayhub.domain.payment.PaymentOrder order = com.lianpayhub.domain.payment.PaymentOrder.manual(
                appId, userId, 0L, "TEST-PURCHASE-RESUME", 990, null, 30, java.time.LocalDateTime.now().plusMinutes(30));
        order.snapshotPlan(plan, product, false);
        order.recordShopRequest("purchase-browser-fixture", com.lianpayhub.domain.payment.PayMode.PAGE);
        order.useOnlineShopChannel(com.lianpayhub.domain.payment.PayChannel.ALIPAY, "alipay",
                java.time.LocalDateTime.now().plusMinutes(30));
        order.recordShopPaymentParams("{\"browserUrl\":\"https://example.test/pay\"}");
        shopOrders.save(order);
        String paymentPath = "/orders/" + order.getOrderNo() + "/payment";
        JsonNode pendingCatalog = apiOk(requestJson(get(browserPath).header("X-Purchase-Session", token), 200));
        assertEquals(order.getOrderNo(), text(pendingCatalog, "/data/pendingBrowserOrders/0/orderNo"));
        assertEquals(plan.getId(), longValue(pendingCatalog, "/data/pendingBrowserOrders/0/planId"));

        JsonNode resumed = apiOk(requestJson(get(browserPath + paymentPath).header("X-Purchase-Session", token), 200));
        assertEquals("https://example.test/pay", text(resumed, "/data/paymentParams/browserUrl"));
        assertEquals("月度会员", text(resumed, "/data/order/shopPlanName"));
        assertEquals(1L, longValue(resumed, "/data/order/durationMonths").longValue());
        assertTrue(resumed.at("/data/order/canResume").asBoolean());
        JsonNode appResume = apiOk(requestJson(get("/api/purchase" + paymentPath).param("appId", appId)
                .header("X-App-Id", appId).header("X-App-Secret", secret).header("Authorization", bearer), 200));
        assertEquals(resumed.at("/data/order/orderNo"), appResume.at("/data/order/orderNo"));

        String wrongBearer = "Bearer " + text(appLogin(appId, secret, "13800007922"), "/data/token");
        assertCode(requestJson(get("/api/purchase" + paymentPath).param("appId", appId)
                .header("X-App-Id", appId).header("X-App-Secret", secret).header("Authorization", wrongBearer), 200), 404);

        jdbc.update("update payment_order set expire_at = ? where order_no = ?",
                java.time.LocalDateTime.now().minusMinutes(1), order.getOrderNo());
        JsonNode expired = apiOk(requestJson(get(browserPath + paymentPath).header("X-Purchase-Session", token), 200));
        assertTrue(expired.at("/data/order/expired").asBoolean());
        assertFalse(expired.at("/data/order/canResume").asBoolean());
        assertEquals(0, expired.at("/data/paymentParams").size());
        JsonNode expiredCatalog = apiOk(requestJson(get(browserPath).header("X-Purchase-Session", token), 200));
        assertEquals(0, expiredCatalog.at("/data/pendingBrowserOrders").size());

        com.lianpayhub.domain.payment.PaymentOrder pointsOrder = shopOrders.save(
                com.lianpayhub.domain.payment.PaymentOrder.manual(appId, userId, 0L, "TEST-PURCHASE-POINT-RECEIPT",
                        500, 100, null, java.time.LocalDateTime.now().plusHours(1)));
        paymentService.markPaidByAdmin(pointsOrder.getId(), "manual-points-confirmed", "admin");
        jdbc.update("update ai_point_purchase_batch set remaining_points = ? where order_id = ?",
                new java.math.BigDecimal("12.345678"), pointsOrder.getId());
        String receiptPath = "/orders/" + pointsOrder.getOrderNo();
        JsonNode receipt = apiOk(requestJson(get(browserPath + receiptPath).header("X-Purchase-Session", token), 200));
        assertEquals("PAID", text(receipt, "/data/payStatus"));
        assertEquals(0, new java.math.BigDecimal("12.345678").compareTo(receipt.at("/data/pointBatch/remainingPoints").decimalValue()));
        assertEquals(100, receipt.at("/data/pointBatch/grantedPoints").asInt());
        assertTrue(receipt.at("/data/paidAt").isTextual());
        assertCode(requestJson(get("/api/purchase" + receiptPath).param("appId", appId)
                .header("X-App-Id", appId).header("X-App-Secret", secret).header("Authorization", wrongBearer), 200), 404);

        jdbc.update("update ai_point_purchase_batch set expires_at = ? where order_id = ?",
                java.time.LocalDateTime.now().minusMinutes(1), pointsOrder.getId());
        JsonNode expiredReceipt = apiOk(requestJson(get(browserPath + receiptPath).header("X-Purchase-Session", token), 200));
        assertTrue(expiredReceipt.at("/data/pointBatch/expired").asBoolean());
        assertEquals(0, expiredReceipt.at("/data/pointBatch/remainingPoints").decimalValue().signum());

        String browserHistory = browserPath + "/orders";
        JsonNode allOrders = apiOk(requestJson(get(browserHistory).header("X-Purchase-Session", token)
                .param("size", "1"), 200));
        assertEquals(2, allOrders.at("/data/totalElements").asInt());
        assertEquals(pointsOrder.getOrderNo(), text(allOrders, "/data/content/0/orderNo"));
        JsonNode pointsOrders = apiOk(requestJson(get(browserHistory).header("X-Purchase-Session", token)
                .param("type", "AI_CREDITS").param("status", "PAID"), 200));
        assertEquals(1, pointsOrders.at("/data/totalElements").asInt());
        assertEquals(pointsOrder.getOrderNo(), text(pointsOrders, "/data/content/0/orderNo"));
        JsonNode vipOrders = apiOk(requestJson(get("/api/purchase/orders").param("appId", appId)
                .param("type", "VIP").param("status", "PENDING")
                .header("X-App-Id", appId).header("X-App-Secret", secret).header("Authorization", bearer), 200));
        assertEquals(1, vipOrders.at("/data/totalElements").asInt());
        assertEquals(order.getOrderNo(), text(vipOrders, "/data/content/0/orderNo"));
        JsonNode noMatch = apiOk(requestJson(get(browserHistory).header("X-Purchase-Session", token)
                .param("type", "VIP").param("status", "PAID"), 200));
        assertEquals(0, noMatch.at("/data/totalElements").asInt());
        assertCode(requestJson(get(browserHistory).header("X-Purchase-Session", token)
                .param("status", "unknown"), 400), 400);

        jdbc.update("update purchase_session set expires_at = ? where app_id = ? and user_id = ?",
                java.time.LocalDateTime.now().minusMinutes(1), appId, userId);
        assertCode(requestJson(get(browserPath).header("X-Purchase-Session", token), 200), 1501);
        assertCode(requestJson(get(browserPath), 200), 1501);
    }

    @Test
    public void decimalAiPointsShouldPersistAndAppearInClientLedger() throws Exception {
        String adminToken = adminToken();
        JsonNode app = createApp(adminToken, "decimal-points-app");
        String appSecret = text(app, "/data/appSecret");
        JsonNode login = appLogin("decimal-points-app", appSecret, "13800006666");
        long userId = longValue(login, "/data/userId");
        String token = text(login, "/data/token");

        JsonNode granted = apiOk(requestJson(post("/admin/api/ai-points/adjust")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":" + userId + ",\"deltaPoints\":0.125,\"reason\":\"精度测试\",\"requestKey\":\"decimal-grant-" + userId + "\"}"), 200));
        assertEquals(0, granted.at("/data/balancePoints").decimalValue().compareTo(new java.math.BigDecimal("0.125")));
        JsonNode deducted = apiOk(requestJson(post("/admin/api/ai-points/adjust")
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
        JsonNode mergePreview = apiOk(requestJson(get("/admin/api/apps/" + longValue(appSingle, "/data/id") + "/account-scope/preview")
                .header("Authorization", "Bearer " + adminToken), 200));
        assertEquals(1, mergePreview.at("/data/conflicts").size());
        assertEquals(1, mergePreview.at("/data/usernameConflicts").size());
        String mergeRequest = "[{\"sourceUserId\":" + isolatedUserId + ",\"targetUserId\":" + firstUserId
                + ",\"dataPolicy\":\"APP_WINS\"},{\"sourceUserId\":" + isolatedUsernameUserId
                + ",\"replacementUsername\":\"localglobaluser\"}]";
        apiOk(requestJson(post("/admin/api/apps/" + longValue(appSingle, "/data/id") + "/account-scope/merge")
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

        requestJson(createOrderRequest(firstUserId, packageId)
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .header("Authorization", "Bearer " + otherAppToken), 403);

        JsonNode order = apiOk(requestJson(createOrderRequest(firstUserId, packageId)
                .header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret)
                .header("Authorization", "Bearer " + firstUserToken), 200));
        assertTrue(text(order, "/data/orderNo").startsWith("LFP"));

        String orderPath = "/api/payment/orders/" + text(order, "/data/orderNo");
        apiOk(requestJson(get(orderPath).header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret).header("Authorization", "Bearer " + firstUserToken), 200));
        assertCode(requestJson(get(orderPath).header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret).header("Authorization", "Bearer " + secondUserToken), 200), 404);
        assertCode(requestJson(get(orderPath).header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret), 200), 404);
        requestJson(get("/api/user/profile").header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret).header("Authorization", "Bearer " + otherAppToken), 403);
        requestJson(get("/api/user/profile").header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret).header("Authorization", "Bearer " + adminToken), 403);
        requestJson(get("/admin/api/auth/me").header("Authorization", "Bearer " + firstUserToken), 401);
        requestJson(get("/api/packages").param("appId", "user-token-app-two")
                .header("X-App-Id", "user-token-app-one").header("X-App-Secret", appOneSecret), 403);
        assertCode(requestJson(post("/api/auth/login").header("X-App-Id", "user-token-app-one")
                .header("X-App-Secret", appOneSecret).contentType(MediaType.APPLICATION_JSON)
                .content("{\"appId\":\"user-token-app-two\",\"mobile\":\"13800003333\"}"), 200), 403);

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
                .param("userId", String.valueOf(firstUserId)), 403);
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
        String admin = adminToken();
        String appSecret = text(createApp(admin, appId), "/data/appSecret");
        JsonNode login = appLogin(appId, appSecret, "13800008888");
        String token = text(login, "/data/accessToken");
        long userId = longValue(login, "/data/userId");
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
        jdbc.update("update user_info set locked_until='2020-01-01 00:00:00' where id=?", userId);
        for (int attempt = 0; attempt < 5; attempt++) {
            assertCode(requestJson(post("/api/auth/password-login")
                    .header("X-App-Id", appId).header("X-App-Secret", appSecret)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"appId\":\"" + appId + "\",\"account\":\"13800008888\","
                            + "\"password\":\"wrong-password\"}"), 200), 400);
        }
        assertTrue(jdbc.queryForObject("select timestampdiff(minute, now(), locked_until) from user_info where id=?",
                Integer.class, userId) >= 29);
        apiOk(requestJson(post("/admin/api/users/" + userId + "/clear-freeze")
                .header("Authorization", "Bearer " + admin), 200));
        apiOk(requestJson(post("/api/auth/password-login").header("X-App-Id", appId)
                .header("X-App-Secret", appSecret).contentType(MediaType.APPLICATION_JSON)
                .content("{\"appId\":\"" + appId + "\",\"account\":\"13800008888\","
                        + "\"password\":\"correct-password-123\"}"), 200));
    }

    @Test
    public void administratorFreezeAndBanHaveSeparateControls() throws Exception {
        String operator = adminToken();
        long id = longValue(apiOk(requestJson(post("/admin/api/admin-users")
                .header("Authorization", "Bearer " + operator)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"freeze-admin\",\"displayName\":\"测试管理员\",\"password\":\"admin-test-123\"}"), 200)),
                "/data/id");
        for (int attempt = 0; attempt < 5; attempt++) {
            assertCode(requestJson(post("/admin/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"username\":\"freeze-admin\",\"password\":\"wrong-test-123\"}"), 200), 400);
        }
        String goodLogin = "{\"username\":\"freeze-admin\",\"password\":\"admin-test-123\"}";
        assertCode(requestJson(post("/admin/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(goodLogin), 200), 429);
        apiOk(requestJson(post("/admin/api/admin-users/" + id + "/clear-freeze")
                .header("Authorization", "Bearer " + operator), 200));
        String previousToken = text(apiOk(requestJson(post("/admin/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(goodLogin), 200)), "/data/token");
        for (String next : new String[] {"DISABLED", "ENABLED"}) {
            apiOk(requestJson(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/admin/api/admin-users/" + id + "/status")
                    .header("Authorization", "Bearer " + operator).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"status\":\"" + next + "\"}"), 200));
        }
        requestJson(get("/admin/api/auth/me").header("Authorization", "Bearer " + previousToken), 401);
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
        JsonNode response = apiOk(requestJson(post("/admin/api/ai-platforms")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)), 200));
        return longValue(response, "/data/id");
    }

    private void connectModelPlatform(String adminToken, String appId, Long platformId, boolean isDefault) throws Exception {
        apiOk(requestJson(post("/admin/api/app-ai-providers")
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
        JsonNode response = apiOk(requestJson(post("/admin/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"admin\",\"password\":\"admin123456\"}"), 200));
        return text(response, "/data/token");
    }

    private JsonNode createApp(String token, String appId) throws Exception {
        return createApp(token, appId, false);
    }

    private JsonNode createApp(String token, String appId, boolean singleAppAccount) throws Exception {
        return apiOk(requestJson(post("/admin/api/apps")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"appId\":\"" + appId + "\",\"appName\":\"" + appId + "\",\"appType\":\"STANDARD\","
                        + "\"needMobileLogin\":true,\"needDeviceVip\":false,\"allowPasswordLogin\":true,\"singleAppAccount\":"
                        + singleAppAccount + "}"), 200));
    }

    private Long createPackage(String token, String appId) throws Exception {
        JsonNode response = apiOk(requestJson(post("/admin/api/packages")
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
        return objectMapper.readTree(result.getResponse().getContentAsByteArray());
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

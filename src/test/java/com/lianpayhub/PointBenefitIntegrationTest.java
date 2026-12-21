package com.lianpayhub;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.domain.app.AppType;
import com.lianpayhub.domain.product.ProductPlan;
import com.lianpayhub.service.ai.AiPointService;
import com.lianpayhub.service.ai.PointBenefitService;
import com.lianpayhub.service.app.AppService;
import com.lianpayhub.service.app.CreateAppCommand;
import com.lianpayhub.service.app.CreateAppResult;
import com.lianpayhub.service.payment.PaymentService;
import com.lianpayhub.service.product.ProductAdminService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.Year;
import java.time.YearMonth;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@MySqlIntegrationTest
@SpringBootTest(properties = {"logging.level.root=WARN", "spring.main.banner-mode=off",
        "lianpayhub.security.api-auth-enabled=false", "lianpayhub.security.sms-code-required=false",
        "lianpayhub.admin.default-username=admin", "lianpayhub.admin.default-password=admin123456"})
@AutoConfigureMockMvc
class PointBenefitIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired AppService apps;
    @Autowired AiPointService points;
    @Autowired PointBenefitService benefits;
    @Autowired ProductAdminService products;
    @Autowired PaymentService payments;
    @Autowired JdbcTemplate jdbc;

    @Test
    void signupAndRecurringClaimsFollowWalletAndPaidMembership() throws Exception {
        CreateAppResult shared = app("benefits-shared", false);
        CreateAppResult other = app("benefits-other", false);
        CreateAppResult local = app("benefits-local", true);
        String admin = ok(post("/admin/auth/login"),
                "{\"username\":\"admin\",\"password\":\"admin123456\"}", null).path("token").asText();
        ok(put("/admin/ai-points/benefit-defaults"),
                "{\"welcome\":1.25,\"daily\":0.25,\"weekly\":2,\"monthly\":3}", admin);
        ok(put("/admin/apps/" + local.getId()), "{\"appName\":\"Benefits Local\",\"needMobileLogin\":true,"
                + "\"singleAppAccount\":true,\"purchase\":{\"pointBenefits\":{\"welcome\":5,\"daily\":6}}}", admin);

        JsonNode login = login(shared, "13800000074");
        JsonNode secondLogin = login(other, "13800000074");
        JsonNode localLogin = login(local, "13800000074");
        long user = login.path("userId").asLong();
        assertEquals(user, secondLogin.path("userId").asLong());
        assertNotEquals(user, localLogin.path("userId").asLong());
        assertAmount("1.25", points.balance(user, shared.getAppId()));
        assertAmount("5", points.balance(localLogin.path("userId").asLong(), local.getAppId()));
        login(shared, "13800000074");
        assertAmount("1.25", points.balance(user, shared.getAppId()));
        assertAmount("6", benefits.status(localLogin.path("userId").asLong(), local.getAppId()).get(0).points);

        String token = login.path("accessToken").asText();
        assertAmount("0.25", ok(get("/api/ai/points/benefits").param("appId", shared.getAppId()), null, token)
                .get(0).path("points").decimalValue());
        JsonNode crossApp = request(get("/api/ai/points/benefits").param("appId", other.getAppId()), null, token);
        assertNotEquals(0, crossApp.path("code").asInt());

        JsonNode product = ok(post("/admin/products"), "{\"appId\":\"benefits-shared\",\"productCode\":\"vip\","
                + "\"productName\":\"VIP\",\"productType\":\"VIP\",\"fulfillmentType\":\"MEMBERSHIP_DURATION\","
                + "\"pointBenefits\":{\"daily\":4.125,\"weekly\":0}}", admin);
        long productId = product.path("id").asLong();
        ProductPlan plan = products.createPlan(productId, "month", "月付", 100, null,
                30, null, null, null, 0, null, null, null, null, null, null);
        com.lianpayhub.domain.payment.PaymentOrder order = payments.createManualShopOrder(shared.getAppId(), user, plan, false, "membership-benefits");
        assertAmount("0.25", benefits.status(user, shared.getAppId()).get(0).points);
        payments.markPaidByAdmin(order.getId(), "benefits-paid", "admin");
        assertAmount("4.125", benefits.status(user, other.getAppId()).get(0).points);
        assertAmount("0", benefits.status(user, shared.getAppId()).get(1).points);
        assertAmount("3", benefits.status(user, shared.getAppId()).get(2).points);

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<PointBenefitService.PeriodStatus> fromOther = () -> {
                start.await();
                return benefits.claim(user, other.getAppId(), PointBenefitService.Period.DAILY);
            };
            Future<PointBenefitService.PeriodStatus> first = pool.submit(fromOther);
            Future<PointBenefitService.PeriodStatus> second = pool.submit(() -> {
                start.await();
                return benefits.claim(user, shared.getAppId(), PointBenefitService.Period.DAILY);
            });
            start.countDown();
            assertAmount("4.125", first.get(15, TimeUnit.SECONDS).claimedPoints);
            assertAmount("4.125", second.get(15, TimeUnit.SECONDS).claimedPoints);
        } finally {
            pool.shutdownNow();
        }
        assertAmount("5.375", points.balance(user, shared.getAppId()));
        JsonNode replay = ok(post("/api/ai/points/benefits/daily/claim").param("appId", shared.getAppId()), null, token);
        assertFalse(replay.path("claimable").asBoolean());
        assertAmount("4.125", replay.path("claimedPoints").decimalValue());
        assertEquals(1, jdbc.queryForObject("select count(*) from ai_point_ledger where user_id=? "
                + "and operation_id='POINT_BENEFIT_DAILY'", Integer.class, user));

        jdbc.update("update member_info set expire_at='2020-01-01 00:00:00' where order_id=?", order.getId());
        assertAmount("0.25", benefits.status(user, shared.getAppId()).get(0).points);
        assertFalse(benefits.status(user, shared.getAppId()).get(0).claimable);
        assertAmount("2", benefits.claim(user, shared.getAppId(), PointBenefitService.Period.WEEKLY).claimedPoints);
        assertAmount("3", benefits.claim(user, shared.getAppId(), PointBenefitService.Period.MONTHLY).claimedPoints);
    }

    @Test
    void shopPlansUseProductMembershipLevelAndSortByCreationTimeForTies() throws Exception {
        CreateAppResult app = app("member-terms", false);
        String admin = ok(post("/admin/auth/login"),
                "{\"username\":\"admin\",\"password\":\"admin123456\"}", null).path("token").asText();
        ok(put("/admin/apps/" + app.getId()), "{\"appName\":\"Shop\",\"needMobileLogin\":true,"
                + "\"purchase\":{\"vip\":true,\"manualPaymentInstructions\":\"测试付款\"}}", admin);
        String user = login(app, "13800000077").path("accessToken").asText();
        JsonNode product = ok(post("/admin/products"), "{\"appId\":\"member-terms\",\"productName\":\"会员\","
                + "\"productType\":\"VIP\",\"membershipLevel\":2}", admin);
        String path = "/admin/products/" + product.path("id").asLong();
        String planBody = "{\"planCode\":\"days\",\"planName\":\"按天\",\"priceCents\":100,\"durationMonths\":0,\"durationDays\":30}";
        JsonNode days = ok(post(path + "/plans"), planBody, admin);
        assertEquals(0, days.path("sortOrder").asInt());
        assertFalse(days.hasNonNull("durationMonths"));
        JsonNode month = ok(post(path + "/plans"), "{\"planCode\":\"month\",\"planName\":\"按月\","
                + "\"priceCents\":100,\"durationMonths\":1,\"durationDays\":3}", admin);
        JsonNode first = ok(post(path + "/plans"), "{\"planCode\":\"first\",\"planName\":\"优先\","
                + "\"priceCents\":100,\"durationMonths\":1,\"sortOrder\":-1}", admin);
        assertNotEquals(0, request(post(path + "/plans"), planBody.replace("\"days\"", "\"missing-days\"")
                .replace(",\"durationDays\":30", ""), admin).path("code").asInt());
        jdbc.update("update product_plan set created_at='2020-01-01 00:00:00' where id=?", month.path("id").asLong());
        JsonNode order = ok(post("/api/purchase/orders").param("appId", app.getAppId()),
                "{\"planId\":" + days.path("id").asLong() + "}", user);
        assertEquals(2, order.path("membershipLevel").asInt());
        assertEquals(30, order.path("membershipDurationDays").asInt());
        ok(put(path), "{\"productName\":\"会员\",\"membershipLevel\":3}", admin);
        JsonNode catalog = ok(get("/api/purchase/catalog").param("appId", app.getAppId()), null, user).path("plans");
        JsonNode adminPlans = ok(get(path), null, admin).path("plans");
        for (JsonNode ordered : new JsonNode[] {catalog, adminPlans}) {
            assertEquals(first.path("id"), ordered.get(0).path("id"));
            assertEquals(month.path("id"), ordered.get(1).path("id"));
            assertEquals(days.path("id"), ordered.get(2).path("id"));
        }
        assertEquals(3, catalog.get(2).path("membershipLevel").asInt());
        assertFalse(adminPlans.get(2).has("membershipLevel"));
        assertEquals(2, payments.publicOrder(order.path("orderNo").asText()).getMembershipLevel());
        JsonNode newOrder = ok(post("/api/purchase/orders").param("appId", app.getAppId()),
                "{\"planId\":" + month.path("id").asLong() + "}", user);
        assertEquals(3, newOrder.path("membershipLevel").asInt());
        assertEquals(1, newOrder.path("durationMonths").asInt());
        assertEquals(3, newOrder.path("membershipDurationDays").asInt());

        com.lianpayhub.domain.payment.PaymentOrder paid = payments.publicOrder(newOrder.path("orderNo").asText());
        payments.markPaidByAdmin(paid.getId(), "combined-initial", "admin");
        int year = Year.now().getValue() + 1;
        LocalDateTime januaryEnd = LocalDateTime.of(year, 1, 31, 12, 0);
        LocalDateTime februaryEnd = YearMonth.of(year, 2).atEndOfMonth().atTime(12, 0);
        String setExpiry = "update member_info set expire_at=? where user_id=? and membership_level=3";
        jdbc.update(setExpiry, java.sql.Timestamp.valueOf(januaryEnd), paid.getUserId());
        String monthOrderBody = "{\"planId\":" + month.path("id").asLong() + "}";
        JsonNode renewal = ok(post("/api/purchase/orders").param("appId", app.getAppId()), monthOrderBody, user);
        payments.markPaidByAdmin(payments.publicOrder(renewal.path("orderNo").asText()).getId(), "combined-renewal", "admin");
        JsonNode membership = ok(get("/api/purchase/catalog").param("appId", app.getAppId()), null, user).path("membership");
        assertEquals(februaryEnd.plusDays(3), LocalDateTime.parse(membership.path("expireAt").asText()));

        jdbc.update(setExpiry, java.sql.Timestamp.valueOf(januaryEnd), paid.getUserId());
        JsonNode oldRenewal = ok(post("/api/purchase/orders").param("appId", app.getAppId()), monthOrderBody, user);
        long oldId = payments.publicOrder(oldRenewal.path("orderNo").asText()).getId();
        jdbc.update("update payment_order set combined_membership_duration=0 where id=?", oldId);
        assertFalse(ok(get("/api/purchase/orders/" + oldRenewal.path("orderNo").asText())
                .param("appId", app.getAppId()), null, user).hasNonNull("membershipDurationDays"));
        payments.markPaidByAdmin(oldId, "legacy-renewal", "admin");
        JsonNode legacyMembership = ok(get("/api/purchase/catalog").param("appId", app.getAppId()), null, user).path("membership");
        assertEquals(februaryEnd, LocalDateTime.parse(legacyMembership.path("expireAt").asText()));
    }

    @Test
    void automaticPlanPricesFollowMonthlyBaseAndManualPricesStayFixed() throws Exception {
        CreateAppResult app = app("automatic-plan-prices", false);
        String admin = ok(post("/admin/auth/login"),
                "{\"username\":\"admin\",\"password\":\"admin123456\"}", null).path("token").asText();
        JsonNode product = ok(post("/admin/products"), "{\"appId\":\"" + app.getAppId() + "\","
                + "\"productName\":\"会员\",\"productType\":\"VIP\"}", admin);
        String path = "/admin/products/" + product.path("id").asLong();
        String automatic = "{\"planCode\":\"quarter\",\"planName\":\"季付\",\"priceCents\":1,"
                + "\"durationMonths\":3,\"autoPrice\":true,\"autoOriginalPrice\":true}";
        assertNotEquals(0, request(post(path + "/plans"), automatic, admin).path("code").asInt());
        JsonNode base = ok(post(path + "/plans"), "{\"planCode\":\"month\",\"planName\":\"月付\","
                + "\"priceCents\":100,\"originalPriceCents\":150,\"durationMonths\":1}", admin);
        String basePath = "/admin/products/plans/" + base.path("id").asLong();
        JsonNode quarter = ok(post(path + "/plans"), automatic, admin);
        assertEquals(300, quarter.path("priceCents").asInt());
        assertEquals(450, quarter.path("originalPriceCents").asInt());
        String quarterPath = "/admin/products/plans/" + quarter.path("id").asLong();
        ok(put(basePath), "{\"planName\":\"月付\",\"priceCents\":199,\"originalPriceCents\":299,\"durationMonths\":1}", admin);
        quarter = ok(get(path), null, admin).path("plans").get(1);
        assertEquals(597, quarter.path("priceCents").asInt());
        assertEquals(897, quarter.path("originalPriceCents").asInt());

        JsonNode halfYear = ok(put(quarterPath), "{\"planName\":\"半年\",\"priceCents\":597,"
                + "\"durationMonths\":6,\"autoPrice\":false,\"autoOriginalPrice\":true}", admin);
        assertEquals(597, halfYear.path("priceCents").asInt());
        assertEquals(1794, halfYear.path("originalPriceCents").asInt());
        ok(put(basePath), "{\"planName\":\"月付\",\"priceCents\":200,\"originalPriceCents\":305,\"durationMonths\":1}", admin);
        ok(delete(basePath), null, admin);
        halfYear = ok(get(path), null, admin).path("plans").get(0);
        assertFalse(halfYear.path("autoOriginalPrice").asBoolean());
        assertEquals(597, halfYear.path("priceCents").asInt());
        assertEquals(1830, halfYear.path("originalPriceCents").asInt());
    }

    @Test
    void productAndPlanTogglesControlCheckoutAndPermanentAccessIsFulfilled() throws Exception {
        CreateAppResult app = app("permanent-shop", false);
        String admin = ok(post("/admin/auth/login"),
                "{\"username\":\"admin\",\"password\":\"admin123456\"}", null).path("token").asText();
        ok(put("/admin/apps/" + app.getId()), "{\"appName\":\"Shop\",\"needMobileLogin\":true,"
                + "\"purchase\":{\"vip\":true,\"manualPaymentInstructions\":\"测试付款\"}}", admin);
        JsonNode user = login(app, "13800000075");
        String token = user.path("accessToken").asText();
        String create = "{\"appId\":\"permanent-shop\",\"productName\":\"永久授权\",\"productType\":\"PERMANENT_ACCESS\"}";
        JsonNode product = ok(post("/admin/products"), create, admin);
        assertEquals(0, product.path("subtypeId").intValue());
        assertEquals(1, ok(post("/admin/products"), create, admin).path("subtypeId").intValue());
        assertEquals(0, ok(post("/admin/products"), create.replace("PERMANENT_ACCESS", "VIP"), admin)
                .path("subtypeId").intValue());

        String productPath = "/admin/products/" + product.path("id").asLong();
        JsonNode saved = ok(put(productPath), "{\"productName\":\"桌面版永久授权\"}", admin);
        assertEquals("桌面版永久授权", saved.path("productName").asText());
        assertEquals(product.path("productCode").asText(), saved.path("productCode").asText());
        JsonNode plan = ok(post(productPath + "/plans"),
                "{\"planCode\":\"lifetime\",\"planName\":\"永久授权\",\"priceCents\":1900}", admin);
        long planId = plan.path("id").asLong();
        String planPath = "/admin/products/plans/" + planId;
        String orderBody = "{\"planId\":" + planId + "}";

        ok(patch(planPath + "/status").param("status", "DISABLED"), null, admin);
        assertEquals(0, ok(get("/api/purchase/catalog").param("appId", app.getAppId()), null, token).path("plans").size());
        assertNotEquals(0, request(post("/api/purchase/orders").param("appId", app.getAppId()), orderBody, token).path("code").asInt());
        ok(patch(planPath + "/status").param("status", "ENABLED"), null, admin);
        ok(patch(productPath + "/status").param("status", "DISABLED"), null, admin);
        assertEquals(0, ok(get("/api/purchase/catalog").param("appId", app.getAppId()), null, token).path("plans").size());
        assertNotEquals(0, request(post("/api/purchase/orders").param("appId", app.getAppId()), orderBody, token).path("code").asInt());
        ok(patch(productPath + "/status").param("status", "ENABLED"), null, admin);

        JsonNode offer = ok(get("/api/purchase/catalog").param("appId", app.getAppId()), null, token).path("plans").get(0);
        assertEquals("桌面版永久授权", offer.path("productName").asText());
        assertEquals("PERMANENT_ACCESS", offer.path("type").asText());
        assertFalse(offer.has("productCode"));
        JsonNode order = ok(post("/api/purchase/orders").param("appId", app.getAppId()), orderBody, token);
        assertTrue(order.path("permanentMembership").asBoolean());
        assertTrue(order.path("manualShopOrder").asBoolean());
        assertFalse(order.hasNonNull("manualPaymentReportedAt"));
        String orderNo = order.path("orderNo").asText();
        long orderId = payments.publicOrder(orderNo).getId();
        String reportPath = "/api/purchase/orders/" + orderNo + "/report-payment";
        String otherToken = login(app, "13800000076").path("accessToken").asText();
        assertNotEquals(0, request(post(reportPath).param("appId", app.getAppId()), null, otherToken).path("code").asInt());
        JsonNode reported = ok(post(reportPath).param("appId", app.getAppId()), null, token);
        assertEquals("PENDING", reported.path("payStatus").asText());
        assertTrue(reported.hasNonNull("manualPaymentReportedAt"));
        assertFalse(ok(get("/api/purchase/catalog").param("appId", app.getAppId()), null, token)
                .path("membership").path("active").asBoolean());
        String shopUrl = ok(post("/api/purchase/session"), "{\"appId\":\"" + app.getAppId() + "\"}", token).path("url").asText();
        JsonNode repeated = ok(post("/public/account-purchase/orders/" + orderNo + "/report-payment")
                .header("X-Purchase-Session", shopUrl.substring(shopUrl.indexOf('#') + 1)), null, null);
        assertEquals(reported.path("manualPaymentReportedAt"), repeated.path("manualPaymentReportedAt"));
        assertEquals(1, jdbc.queryForObject("select count(*) from payment_event_log where order_id=? "
                + "and event_type='MANUAL_PAYMENT_REPORTED' and operator_type='USER'", Integer.class, orderId));
        jdbc.update("update payment_order set expire_at='2020-01-01 00:00:00' where id=?", orderId);
        String unreportedOrder = ok(post("/api/purchase/orders").param("appId", app.getAppId()),
                orderBody, otherToken).path("orderNo").asText();
        jdbc.update("update payment_order set expire_at='2020-01-01 00:00:00' where order_no=?", unreportedOrder);
        assertNotEquals(0, request(post("/api/purchase/orders/" + unreportedOrder + "/report-payment")
                .param("appId", app.getAppId()), null, otherToken).path("code").asInt());
        payments.closeExpiredOrders();
        assertEquals("PENDING", payments.publicOrder(orderNo).getPayStatus().name());
        assertEquals("CANCELLED", payments.publicOrder(unreportedOrder).getPayStatus().name());
        assertNotEquals(0, request(post("/api/purchase/orders").param("appId", app.getAppId()), orderBody, token).path("code").asInt());
        payments.markPaidByAdmin(orderId, "permanent-paid", "admin");
        ok(patch(planPath + "/status").param("status", "DISABLED"), null, admin);
        JsonNode membership = ok(get("/api/purchase/catalog").param("appId", app.getAppId()), null, token).path("membership");
        assertTrue(membership.path("active").asBoolean());
        assertTrue(membership.path("permanent").asBoolean());
        ok(patch(planPath + "/status").param("status", "ENABLED"), null, admin);
        assertNotEquals(0, request(post("/api/purchase/orders").param("appId", app.getAppId()), orderBody, token).path("code").asInt());
        assertEquals(1, ok(get("/api/purchase/orders").param("appId", app.getAppId()).param("type", "PERMANENT_ACCESS"),
                null, token).path("totalElements").intValue());
        assertEquals(0, ok(get("/api/purchase/orders").param("appId", app.getAppId()).param("type", "VIP"),
                null, token).path("totalElements").intValue());
        ok(delete(planPath), null, admin);
        assertTrue(ok(get(productPath), null, admin).path("subtypeLocked").asBoolean());
        assertNotEquals(0, request(delete(productPath), null, admin).path("code").asInt());
    }

    private CreateAppResult app(String appId, boolean isolated) {
        return apps.createApp(new CreateAppCommand(appId, appId, AppType.STANDARD, true, false,
                false, isolated, true, 30, 43200, false, 0L, null));
    }

    private JsonNode login(CreateAppResult app, String mobile) throws Exception {
        return ok(post("/api/auth/login"), "{\"appId\":\"" + app.getAppId() + "\",\"mobile\":\"" + mobile + "\"}", null);
    }

    private JsonNode ok(MockHttpServletRequestBuilder request, String body, String token) throws Exception {
        JsonNode result = request(request, body, token);
        assertEquals(0, result.path("code").asInt(), result.path("message").asText());
        return result.path("data");
    }

    private JsonNode request(MockHttpServletRequestBuilder request, String body, String token) throws Exception {
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(body);
        if (token != null) request.header("Authorization", "Bearer " + token);
        return mapper.readTree(mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
    }

    private void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }
}

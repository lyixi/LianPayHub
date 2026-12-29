package com.lianpayhub;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lianpayhub.domain.app.AppType;
import com.lianpayhub.domain.product.ProductPlan;
import com.lianpayhub.service.ai.AiPointBalanceDetails;
import com.lianpayhub.service.ai.AiPointService;
import com.lianpayhub.service.ai.PointBenefitService;
import com.lianpayhub.service.app.AppService;
import com.lianpayhub.service.app.CreateAppCommand;
import com.lianpayhub.service.app.CreateAppResult;
import com.lianpayhub.service.payment.PaymentService;
import com.lianpayhub.service.product.ProductAdminService;
import java.math.BigDecimal;
import java.time.Duration;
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
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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
        String admin = ok(post("/admin/api/auth/login"),
                "{\"username\":\"admin\",\"password\":\"admin123456\"}", null).path("token").asText();
        ok(put("/admin/api/ai-points/benefit-defaults"),
                "{\"welcome\":1.25,\"daily\":0.25,\"weekly\":2,\"monthly\":3,"
                        + "\"terms\":{\"weekly\":{\"name\":\"每周补给\",\"validityAmount\":14,\"validityUnit\":\"DAY\"}}}", admin);
        ok(put("/admin/api/apps/" + shared.getId()), "{\"appName\":\"Benefits Shared\",\"needMobileLogin\":true,"
                + "\"purchase\":{\"pointBenefits\":{\"terms\":{\"monthly\":{\"name\":\"APP 月度补给\","
                + "\"validityAmount\":2,\"validityUnit\":\"MONTH\"}}}}}", admin);
        ok(put("/admin/api/apps/" + local.getId()), "{\"appName\":\"Benefits Local\",\"needMobileLogin\":true,"
                + "\"singleAppAccount\":true,\"purchase\":{\"pointBenefits\":{\"welcome\":5,\"daily\":6}}}", admin);

        LocalDateTime beforeSignup = LocalDateTime.now();
        JsonNode login = login(shared, "13800000074");
        JsonNode secondLogin = login(other, "13800000074");
        JsonNode localLogin = login(local, "13800000074");
        long user = login.path("userId").asLong();
        assertEquals(user, secondLogin.path("userId").asLong());
        assertNotEquals(user, localLogin.path("userId").asLong());
        assertAmount("1.25", points.balance(user, shared.getAppId()));
        AiPointBalanceDetails.Group welcome = points.balanceDetails(user, shared.getAppId()).groups.get(1);
        assertEquals("WELCOME", welcome.source);
        assertEquals("新用户赠点", welcome.name);
        assertFalse(welcome.expiresAt.isBefore(beforeSignup.plusYears(1).minusSeconds(1)));
        assertFalse(welcome.expiresAt.isAfter(LocalDateTime.now().plusYears(1)));
        assertAmount("5", points.balance(localLogin.path("userId").asLong(), local.getAppId()));
        login(shared, "13800000074");
        assertAmount("1.25", points.balance(user, shared.getAppId()));
        assertAmount("6", benefits.status(localLogin.path("userId").asLong(), local.getAppId()).get(0).points);

        String token = login.path("accessToken").asText();
        assertAmount("0.25", ok(get("/api/ai/points/benefits").param("appId", shared.getAppId()), null, token)
                .get(0).path("points").decimalValue());
        JsonNode crossApp = request(get("/api/ai/points/benefits").param("appId", other.getAppId()), null, token);
        assertNotEquals(0, crossApp.path("code").asInt());

        JsonNode product = ok(post("/admin/api/products"), "{\"appId\":\"benefits-shared\",\"productCode\":\"vip\","
                + "\"productName\":\"VIP\",\"productType\":\"VIP\",\"fulfillmentType\":\"MEMBERSHIP_DURATION\","
                + "\"pointBenefits\":{\"daily\":4.125,\"weekly\":0,\"terms\":{\"daily\":{\"name\":\"会员每日补给\"}}}}", admin);
        long productId = product.path("id").asLong();
        ProductPlan plan = products.createPlan(productId, "month", "月付", 100, null,
                30, null, null, null, 0, null, null, null, null, null, null, null, null, null);
        com.lianpayhub.domain.payment.PaymentOrder order = payments.createManualShopOrder(shared.getAppId(), user, plan, false, "membership-benefits");
        assertAmount("0.25", benefits.status(user, shared.getAppId()).get(0).points);
        payments.markPaidByAdmin(order.getId(), "benefits-paid", "admin");
        // The production membership table stores start_at with second precision.
        jdbc.update("update member_info set start_at=? where order_id=?", LocalDateTime.now().minusSeconds(1), order.getId());
        assertAmount("4.125", benefits.status(user, other.getAppId()).get(0).points);
        assertAmount("0", benefits.status(user, shared.getAppId()).get(1).points);
        assertAmount("3", benefits.status(user, shared.getAppId()).get(2).points);

        LocalDateTime beforeClaim = LocalDateTime.now();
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
        AiPointBalanceDetails.Group daily = points.balanceDetails(user, shared.getAppId()).groups.get(1);
        assertEquals("DAILY", daily.source);
        assertEquals("会员每日补给", daily.name);
        assertFalse(daily.expiresAt.isBefore(beforeClaim.plusMonths(1).minusSeconds(1)));
        assertFalse(daily.expiresAt.isAfter(LocalDateTime.now().plusMonths(1)));
        points.adjust(user, shared.getAppId(), new BigDecimal("-4.25"), "spend-daily-then-welcome", "test");
        assertAmount("0", jdbc.queryForObject(
                "select remaining_points from ai_point_purchase_batch where user_id=? and benefit_type='DAILY'",
                BigDecimal.class, user));
        assertAmount("1.125", points.balance(user, shared.getAppId()));
        jdbc.update("update ai_point_purchase_batch set expires_at=? where user_id=? and benefit_type='WELCOME'",
                LocalDateTime.now().minusDays(1), user);
        assertAmount("0", points.balance(user, shared.getAppId()));
        AiPointBalanceDetails.Group expired = points.balanceDetails(user, shared.getAppId()).groups.get(2);
        assertEquals("WELCOME", expired.source);
        assertEquals(AiPointBalanceDetails.Status.EXPIRED, expired.status);
        assertAmount("0", expired.remainingPoints);

        jdbc.update("update member_info set expire_at='2020-01-01 00:00:00' where order_id=?", order.getId());
        assertAmount("0.25", benefits.status(user, shared.getAppId()).get(0).points);
        assertFalse(benefits.status(user, shared.getAppId()).get(0).claimable);
        assertAmount("2", benefits.claim(user, shared.getAppId(), PointBenefitService.Period.WEEKLY).claimedPoints);
        assertAmount("3", benefits.claim(user, shared.getAppId(), PointBenefitService.Period.MONTHLY).claimedPoints);
        java.util.List<AiPointBalanceDetails.Group> finalBatches = points.balanceDetails(user, shared.getAppId()).groups;
        assertEquals("每周补给", finalBatches.get(1).name);
        assertEquals(LocalDateTime.now().toLocalDate().plusDays(14), finalBatches.get(1).expiryDate);
        assertEquals("APP 月度补给", finalBatches.get(2).name);
        assertEquals(LocalDateTime.now().toLocalDate().plusMonths(2), finalBatches.get(2).expiryDate);
        assertEquals("会员每日补给", finalBatches.get(3).name);
    }

    @Test
    void shopPlansUseProductMembershipLevelAndSortByCreationTimeForTies() throws Exception {
        CreateAppResult app = app("member-terms", false);
        String admin = ok(post("/admin/api/auth/login"),
                "{\"username\":\"admin\",\"password\":\"admin123456\"}", null).path("token").asText();
        ok(put("/admin/api/apps/" + app.getId()), "{\"appName\":\"Shop\",\"needMobileLogin\":true,"
                + "\"purchase\":{\"vip\":true,\"manualPaymentInstructions\":\"测试付款\"}}", admin);
        String user = login(app, "13800000077").path("accessToken").asText();
        JsonNode product = ok(post("/admin/api/products"), "{\"appId\":\"member-terms\",\"productName\":\"会员\","
                + "\"productType\":\"VIP\",\"membershipLevel\":2}", admin);
        String path = "/admin/api/products/" + product.path("id").asLong();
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
        String admin = ok(post("/admin/api/auth/login"),
                "{\"username\":\"admin\",\"password\":\"admin123456\"}", null).path("token").asText();
        JsonNode product = ok(post("/admin/api/products"), "{\"appId\":\"" + app.getAppId() + "\","
                + "\"productName\":\"会员\",\"productType\":\"VIP\"}", admin);
        String path = "/admin/api/products/" + product.path("id").asLong();
        String automatic = "{\"planCode\":\"quarter\",\"planName\":\"季付\",\"priceCents\":1,"
                + "\"durationMonths\":3,\"autoPrice\":true,\"autoOriginalPrice\":true}";
        assertNotEquals(0, request(post(path + "/plans"), automatic, admin).path("code").asInt());
        JsonNode base = ok(post(path + "/plans"), "{\"planCode\":\"month\",\"planName\":\"月付\","
                + "\"priceCents\":100,\"originalPriceCents\":150,\"durationMonths\":1}", admin);
        String basePath = "/admin/api/products/plans/" + base.path("id").asLong();
        JsonNode quarter = ok(post(path + "/plans"), automatic, admin);
        assertEquals(300, quarter.path("priceCents").asInt());
        assertEquals(450, quarter.path("originalPriceCents").asInt());
        String quarterPath = "/admin/api/products/plans/" + quarter.path("id").asLong();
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
    void storefrontPreviewListsTheSameProductsAsAppCatalog() throws Exception {
        CreateAppResult app = app("storefront-preview", true);
        String admin = ok(post("/admin/api/auth/login"),
                "{\"username\":\"admin\",\"password\":\"admin123456\"}", null).path("token").asText();
        ok(put("/admin/api/apps/" + app.getId()), "{\"appName\":\"购买页预览\",\"needMobileLogin\":true,"
                + "\"purchase\":{\"vip\":true,\"points\":true}}", admin);
        for (String name : new String[] {"VIP", "SVIP", "未上架会员"}) {
            ObjectNode product = mapper.createObjectNode().put("appId", app.getAppId())
                    .put("productType", "VIP").put("productName", name).put("displayGroup", "会员");
            JsonNode created = ok(post("/admin/api/products"), product.toString(), admin);
            String productPath = "/admin/api/products/" + created.path("id").asLong();
            ok(post(productPath + "/plans"),
                    "{\"planName\":\"月付\",\"planCode\":\"month\",\"priceCents\":1000,\"durationMonths\":1}", admin);
            if ("未上架会员".equals(name)) ok(patch(productPath + "/status").param("status", "DISABLED"), null, admin);
        }
        String token = login(app, "13800000091").path("accessToken").asText();
        JsonNode catalog = ok(get("/api/purchase/catalog").param("appId", app.getAppId()), null, token);
        JsonNode preview = ok(get("/admin/api/account-purchase/preview").param("appId", app.getAppId())
                .param("storefront", "true").param("productId", catalog.path("plans").get(0).path("productId").asText()), null, admin);
        assertEquals(2, preview.path("plans").size());
        assertEquals(catalog.path("plans"), preview.path("plans"));
    }

    @Test
    void purchaseLimitsReserveUntilPaidCancelledOrExpired() throws Exception {
        CreateAppResult app = app("purchase-limits", true);
        String admin = ok(post("/admin/api/auth/login"),
                "{\"username\":\"admin\",\"password\":\"admin123456\"}", null).path("token").asText();
        ok(put("/admin/api/apps/" + app.getId()), "{\"appName\":\"限购测试\",\"needMobileLogin\":true,"
                + "\"purchase\":{\"points\":true,\"manualPaymentInstructions\":\"测试付款\"}}", admin);
        JsonNode buyer = login(app, "13800000089");
        String token = buyer.path("accessToken").asText();
        long userId = buyer.path("userId").asLong();
        JsonNode product = ok(post("/admin/api/products"), "{\"appId\":\"purchase-limits\",\"productName\":\"点数包\","
                + "\"productType\":\"AI_CREDITS\",\"purchaseLimit\":2}", admin);
        String productPath = "/admin/api/products/" + product.path("id").asLong();
        for (int i = 0; i < 3; i++) {
            ObjectNode plan = mapper.createObjectNode().put("planCode", "points_" + i)
                    .put("planName", "方案 " + i).put("priceCents", 100).put("creditAmount", 100);
            if (i == 0) plan.put("purchaseLimit", 1);
            ok(post(productPath + "/plans"), plan.toString(), admin);
        }
        java.util.List<ProductPlan> plans = products.detail(product.path("id").asLong()).getPlans();
        java.util.function.Function<Integer, com.lianpayhub.domain.payment.PaymentOrder> purchase =
                i -> payments.createManualShopOrder(app.getAppId(), userId, plans.get(i), true, null);
        com.lianpayhub.domain.payment.PaymentOrder first = purchase.apply(0);
        assertEquals(com.lianpayhub.common.error.ErrorCode.PURCHASE_ORDER_PENDING,
                assertThrows(com.lianpayhub.common.error.BusinessException.class, () -> purchase.apply(0)).errorCode());
        com.lianpayhub.domain.payment.PaymentOrder second = purchase.apply(1);
        JsonNode catalog = ok(get("/api/purchase/catalog").param("appId", app.getAppId()), null, token);
        assertEquals(2, catalog.path("plans").get(0).path("productPurchaseLimit").asInt());
        assertEquals(1, catalog.path("plans").get(0).path("purchaseLimit").asInt());
        assertEquals(2, catalog.path("activeOrders").size());
        assertTrue(catalog.path("pendingBrowserOrders").isEmpty());
        assertEquals(com.lianpayhub.common.error.ErrorCode.PURCHASE_LIMIT_REACHED,
                assertThrows(com.lianpayhub.common.error.BusinessException.class, () -> purchase.apply(2)).errorCode());
        assertEquals("CANCELLED", ok(post("/api/purchase/orders/" + second.getOrderNo() + "/cancel")
                .param("appId", app.getAppId()), null, token).path("closureStatus").asText());
        second = purchase.apply(1);
        jdbc.update("update payment_order set expire_at=? where id=?", LocalDateTime.now().minusMinutes(1), second.getId());
        second = purchase.apply(1);
        payments.markPaidByAdmin(first.getId(), "paid-quota-first", "admin");
        assertEquals(com.lianpayhub.common.error.ErrorCode.PURCHASE_LIMIT_REACHED,
                assertThrows(com.lianpayhub.common.error.BusinessException.class, () -> purchase.apply(0)).errorCode());
        payments.markPaidByAdmin(second.getId(), "paid-quota-second", "admin");
        assertEquals(com.lianpayhub.common.error.ErrorCode.PURCHASE_LIMIT_REACHED,
                assertThrows(com.lianpayhub.common.error.BusinessException.class, () -> purchase.apply(2)).errorCode());
        JsonNode updated = ok(put(productPath), "{\"productName\":\"点数包\",\"purchaseLimit\":null}", admin);
        assertTrue(updated.path("purchaseLimit").isNull());
        assertNotNull(purchase.apply(2));

        ok(put(productPath), "{\"productName\":\"点数包\",\"purchaseLimit\":1}", admin);
        long otherUser = login(app, "13800000090").path("userId").asLong();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            java.util.function.Function<Integer, Callable<Boolean>> buy = i -> () -> {
                start.await();
                try {
                    payments.createManualShopOrder(app.getAppId(), otherUser, plans.get(i), true, null);
                    return true;
                } catch (com.lianpayhub.common.error.BusinessException ex) {
                    assertEquals(com.lianpayhub.common.error.ErrorCode.PURCHASE_LIMIT_REACHED, ex.errorCode());
                    return false;
                }
            };
            Future<Boolean> a = pool.submit(buy.apply(0));
            Future<Boolean> b = pool.submit(buy.apply(1));
            start.countDown();
            assertNotEquals(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void pointValidityResolvesAtPurchaseAndKeepsPermanentBatchesSpendable() throws Exception {
        CreateAppResult app = app("points-validity", true);
        String admin = ok(post("/admin/api/auth/login"),
                "{\"username\":\"admin\",\"password\":\"admin123456\"}", null).path("token").asText();
        ok(put("/admin/api/apps/" + app.getId()), "{\"appName\":\"点数商城\",\"needMobileLogin\":true,"
                + "\"purchase\":{\"points\":true,\"manualPaymentInstructions\":\"测试付款\",\"pointValidityDays\":60,"
                + "\"pointBenefits\":{\"welcome\":0}}}", admin);
        JsonNode buyer = login(app, "13800000086");
        long userId = buyer.path("userId").asLong();
        String token = buyer.path("accessToken").asText();

        JsonNode product = ok(post("/admin/api/products"), "{\"appId\":\"points-validity\",\"productName\":\"创作点数\","
                + "\"productType\":\"AI_CREDITS\",\"displayGroup\":\"创作补给\","
                + "\"pointValidityUnit\":\"MONTH\",\"pointValidityAmount\":30}", admin);
        String productPath = "/admin/api/products/" + product.path("id").asLong();
        String[] modes = {"PRODUCT", "APP", "PERMANENT", "HOUR"};
        int[] amounts = {1000, 2000, 3000, 4000};
        for (int i = 0; i < modes.length; i++) {
            ObjectNode body = mapper.createObjectNode().put("planCode", "credits_" + i).put("planName", modes[i])
                    .put("priceCents", 100).put("creditAmount", amounts[i]).put("pointValidityUnit", modes[i]);
            if ("HOUR".equals(modes[i])) body.put("pointValidityAmount", 12);
            ok(post(productPath + "/plans"), body.toString(), admin);
        }
        JsonNode catalog = ok(get("/api/purchase/catalog").param("appId", app.getAppId()), null, token).path("plans");
        assertEquals(4, catalog.size());
        assertEquals("创作补给", catalog.get(0).path("displayGroup").asText());
        assertEquals("MONTH", catalog.get(0).path("pointValidityUnit").asText());
        assertEquals(30, catalog.get(0).path("pointValidityAmount").asInt());
        assertEquals("DAY", catalog.get(1).path("pointValidityUnit").asText());
        assertEquals(60, catalog.get(1).path("pointValidityAmount").asInt());
        assertEquals("PERMANENT", catalog.get(2).path("pointValidityUnit").asText());
        assertEquals(12, catalog.get(3).path("pointValidityAmount").asInt());

        java.util.List<ProductPlan> plans = products.detail(product.path("id").asLong()).getPlans();
        java.util.List<com.lianpayhub.domain.payment.PaymentOrder> orders = new java.util.ArrayList<>();
        for (int i = 0; i < plans.size(); i++) {
            orders.add(payments.createManualShopOrder(app.getAppId(), userId, plans.get(i), true, "validity-" + i));
        }
        ok(put(productPath), "{\"productName\":\"创作点数\",\"displayGroup\":\"创作补给\","
                + "\"pointValidityUnit\":\"DAY\",\"pointValidityAmount\":1}", admin);
        for (int i = 0; i < orders.size(); i++) payments.markPaidByAdmin(orders.get(i).getId(), "point-validity-" + i, "admin");

        for (int i = 0; i < orders.size(); i++) {
            JsonNode order = ok(get("/api/purchase/orders/" + orders.get(i).getOrderNo()).param("appId", app.getAppId()), null, token);
            JsonNode batch = order.path("pointBatch");
            assertFalse(batch.path("expired").asBoolean());
            LocalDateTime paid = LocalDateTime.parse(order.path("paidAt").asText());
            if (i == 2) assertTrue(batch.path("expiresAt").isNull());
            else {
                LocalDateTime expected = i == 0 ? paid.plusMonths(30) : i == 1 ? paid.plusDays(60) : paid.plusHours(12);
                LocalDateTime expiry = LocalDateTime.parse(batch.path("expiresAt").asText());
                // Older production schemas store paid_at with second precision and batch expiry with microsecond precision.
                assertTrue(Duration.between(expected, expiry).abs().compareTo(Duration.ofSeconds(1)) < 0);
            }
        }
        points.adjust(userId, app.getAppId(), new BigDecimal("-7500"), "spend-purchased-batches", "test");
        assertAmount("2500", jdbc.queryForObject(
                "select remaining_points from ai_point_purchase_batch where order_id=?", BigDecimal.class, orders.get(2).getId()));

        String wallet = points.walletId(app.getAppId());
        LocalDateTime sharedExpiryDate = LocalDateTime.now().toLocalDate().plusDays(5).atTime(9, 0);
        points.grant(userId, app.getAppId(), new BigDecimal("100.25"), "permanent-details-test", "POINT_BENEFIT_DAILY");
        points.grantPurchasedPoints(userId, app.getAppId(), wallet, 30, 99010L, sharedExpiryDate);
        points.grantPurchasedPoints(userId, app.getAppId(), wallet, 70, 99011L, sharedExpiryDate.plusHours(2));
        points.grantPurchasedPoints(userId, app.getAppId(), "other-wallet", 9000, 99012L, sharedExpiryDate);
        points.grantPurchasedPoints(userId, app.getAppId(), wallet, 80, 99013L, sharedExpiryDate.minusDays(6));

        JsonNode session = ok(post("/api/purchase/session"), "{\"appId\":\"" + app.getAppId() + "\"}", token);
        String pageUrl = session.path("url").asText();
        String browserToken = pageUrl.substring(pageUrl.indexOf('#') + 1);
        String detailsPath = "/public/account-purchase/point-balances";
        assertEquals(1501, request(get(detailsPath), null, null).path("code").asInt());
        JsonNode details = ok(get(detailsPath).header("X-Purchase-Session", browserToken), null, null);
        assertAmount("2700.25", details.path("balancePoints").decimalValue());
        JsonNode groups = details.path("groups");
        assertEquals("PERMANENT", groups.get(0).path("status").asText());
        assertAmount("3100.25", groups.get(0).path("totalPoints").decimalValue());
        assertAmount("2600.25", groups.get(0).path("remainingPoints").decimalValue());
        assertEquals("ACTIVE", groups.get(1).path("status").asText());
        assertEquals(sharedExpiryDate.toLocalDate().toString(), groups.get(1).path("expiryDate").asText());
        assertEquals(sharedExpiryDate, LocalDateTime.parse(groups.get(1).path("expiresAt").asText()));
        assertAmount("30", groups.get(1).path("totalPoints").decimalValue());
        assertAmount("30", groups.get(1).path("remainingPoints").decimalValue());
        assertEquals("ACTIVE", groups.get(2).path("status").asText());
        assertEquals(sharedExpiryDate.toLocalDate().toString(), groups.get(2).path("expiryDate").asText());
        assertAmount("70", groups.get(2).path("totalPoints").decimalValue());
        assertEquals("USED", groups.get(3).path("status").asText());
        assertEquals("PRODUCT", groups.get(3).path("name").asText());
        assertEquals("PURCHASE", groups.get(3).path("source").asText());
        assertEquals("EXPIRED", groups.get(groups.size()-1).path("status").asText());
        assertAmount("80", groups.get(groups.size()-1).path("totalPoints").decimalValue());
        assertAmount("0", groups.get(groups.size()-1).path("remainingPoints").decimalValue());
    }

    @Test
    void productAndPlanTogglesControlCheckoutAndPermanentAccessIsFulfilled() throws Exception {
        CreateAppResult app = app("permanent-shop", false);
        String admin = ok(post("/admin/api/auth/login"),
                "{\"username\":\"admin\",\"password\":\"admin123456\"}", null).path("token").asText();
        ok(put("/admin/api/apps/" + app.getId()), "{\"appName\":\"Shop\",\"needMobileLogin\":true,"
                + "\"purchase\":{\"vip\":true,\"manualPaymentInstructions\":\"测试付款\"}}", admin);
        JsonNode user = login(app, "13800000075");
        String token = user.path("accessToken").asText();
        String create = "{\"appId\":\"permanent-shop\",\"productName\":\"永久授权\",\"productType\":\"PERMANENT_ACCESS\"}";
        JsonNode product = ok(post("/admin/api/products"), create, admin);
        assertEquals(0, product.path("subtypeId").intValue());
        assertEquals(1, ok(post("/admin/api/products"), create, admin).path("subtypeId").intValue());
        assertEquals(0, ok(post("/admin/api/products"), create.replace("PERMANENT_ACCESS", "VIP"), admin)
                .path("subtypeId").intValue());

        String productPath = "/admin/api/products/" + product.path("id").asLong();
        JsonNode saved = ok(put(productPath), "{\"productName\":\"桌面版永久授权\"}", admin);
        assertEquals("桌面版永久授权", saved.path("productName").asText());
        assertEquals(product.path("productCode").asText(), saved.path("productCode").asText());
        JsonNode plan = ok(post(productPath + "/plans"),
                "{\"planCode\":\"lifetime\",\"planName\":\"永久授权\",\"priceCents\":1900}", admin);
        long planId = plan.path("id").asLong();
        String planPath = "/admin/api/products/plans/" + planId;
        String orderBody = "{\"planId\":" + planId + "}";

        ok(patch(planPath + "/status").param("status", "DISABLED"), null, admin);
        JsonNode productList = ok(get("/admin/api/products").param("appId", app.getAppId()), null, admin);
        assertEquals(3, productList.size());
        assertEquals(product.path("id").asLong(), productList.get(0).path("id").asLong());
        assertEquals("Shop", productList.get(0).path("appName").asText());
        assertEquals("桌面版永久授权", productList.get(0).path("productName").asText());
        assertEquals(1, productList.get(0).path("planCount").asInt(-1));
        assertEquals(0, productList.get(1).path("planCount").asInt(-1));
        app("permanent-target", false);
        ObjectNode copyBody = mapper.createObjectNode().put("productCode", "copy")
                .put("productName", "永久授权副本").put("productType", "PERMANENT_ACCESS").put("subtypeId", 2);
        ok(post("/admin/api/products"), copyBody.put("appId", "permanent-target").toString(), admin);
        JsonNode copy = ok(post("/admin/api/products"), copyBody.put("appId", app.getAppId()).toString(), admin);
        String copyPath = "/admin/api/products/" + copy.path("id").asLong();
        assertTrue(ok(get(copyPath), null, admin).path("appTransferAllowed").asBoolean());
        String transfer = "{\"appId\":\"permanent-target\",\"productName\":\"永久授权副本\"}";
        JsonNode moved = ok(put(copyPath), transfer, admin);
        assertEquals("permanent-target", moved.path("appId").asText());
        assertNotEquals("copy", moved.path("productCode").asText());
        JsonNode targetProducts = ok(get("/admin/api/products").param("appId", "permanent-target"), null, admin);
        assertEquals(2, targetProducts.size());
        assertEquals(0, targetProducts.get(1).path("planCount").asInt(-1));
        assertEquals(3, targetProducts.get(1).path("subtypeId").asInt(-1));
        assertTrue(ok(get(productPath), null, admin).path("appTransferAllowed").asBoolean());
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
        JsonNode orderedProduct = ok(get(productPath), null, admin);
        assertTrue(orderedProduct.path("identityLocked").asBoolean());
        assertFalse(orderedProduct.path("appTransferAllowed").asBoolean());
        assertEquals(planId, orderedProduct.path("orderedPlanIds").get(0).asLong());
        assertNotEquals(0, request(put(productPath), transfer, admin).path("code").asInt());
        assertNotEquals(0, request(put(productPath), "{\"productName\":\"新名称\",\"productCode\":\"changed\"}",
                admin).path("code").asInt());
        assertNotEquals(0, request(put(productPath), "{\"productName\":\"新名称\",\"productType\":\"FEATURE\"}",
                admin).path("code").asInt());
        assertNotEquals(0, request(put(planPath), "{\"planName\":\"新方案\",\"planCode\":\"changed\",\"priceCents\":2000}",
                admin).path("code").asInt());
        assertEquals(2000, ok(put(planPath), "{\"planName\":\"新方案\",\"priceCents\":2000,\"purchaseLimit\":3}", admin)
                .path("priceCents").asInt());
        assertEquals("新名称", ok(put(productPath), "{\"productName\":\"新名称\",\"purchaseLimit\":4}", admin)
                .path("productName").asText());
        long draftPlanId = ok(post(productPath + "/plans"),
                "{\"planName\":\"草稿\",\"planCode\":\"draft\",\"priceCents\":2500}", admin).path("id").asLong();
        String draftPlanPath = "/admin/api/products/plans/" + draftPlanId;
        assertEquals("renamed-draft", ok(put(draftPlanPath),
                "{\"planName\":\"草稿\",\"planCode\":\"renamed-draft\",\"priceCents\":2500}", admin).path("planCode").asText());
        assertTrue(order.path("permanentMembership").asBoolean());
        assertTrue(order.path("manualShopOrder").asBoolean());
        assertFalse(order.hasNonNull("manualPaymentReportedAt"));
        String orderNo = order.path("orderNo").asText();
        long orderId = payments.publicOrder(orderNo).getId();
        assertEquals(1900, payments.publicOrder(orderNo).getAmountCents());
        assertEquals("永久授权", payments.publicOrder(orderNo).getShopPlanName());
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
        assertEquals("EXPIRED", ok(get("/api/purchase/orders/" + unreportedOrder)
                .param("appId", app.getAppId()), null, otherToken).path("closureStatus").asText());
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

    @Test
    void draftCatalogIdentityCanChangeWithCompatiblePlans() throws Exception {
        app("draft-catalog", false);
        app("draft-target", false);
        String admin = ok(post("/admin/api/auth/login"),
                "{\"username\":\"admin\",\"password\":\"admin123456\"}", null).path("token").asText();
        long productId = ok(post("/admin/api/products"),
                "{\"appId\":\"draft-catalog\",\"productCode\":\"old-code\",\"productName\":\"草稿商品\",\"productType\":\"OTHER\"}",
                admin).path("id").asLong();
        String productPath = "/admin/api/products/" + productId;
        long planId = ok(post(productPath + "/plans"),
                "{\"planCode\":\"old-plan\",\"planName\":\"草稿方案\",\"priceCents\":1900}", admin).path("id").asLong();
        String planPath = "/admin/api/products/plans/" + planId;
        ObjectNode page = mapper.createObjectNode().put("appId", "draft-catalog").put("pageSlug", "draft")
                .put("title", "测试").put("layoutType", "CARD_GRID")
                .put("defaultProductCode", "old-code").put("defaultPlanCode", "old-plan");
        long pageId = ok(post("/admin/api/purchase-pages"), page.toString(), admin).path("id").asLong();
        String pagePath = "/admin/api/purchase-pages/" + pageId;
        long meteredId = ok(post("/admin/api/products"),
                "{\"appId\":\"draft-catalog\",\"productName\":\"空间容量\",\"productType\":\"METERED_RECHARGE\"}",
                admin).path("id").asLong();
        ok(post("/admin/api/products/" + meteredId + "/plans"),
                "{\"planCode\":\"storage\",\"planName\":\"容量方案\",\"priceCents\":1900}", admin);
        assertEquals(404, request(get("/public/purchase-pages/draft"), null, null).path("code").asInt());
        ok(patch(pagePath + "/status"), "{\"status\":\"PUBLISHED\"}", admin);
        JsonNode published = ok(get("/public/purchase-pages/draft"), null, null);
        assertEquals(1, published.path("products").size());
        assertTrue(published.path("app").has("appName"));
        assertFalse(published.path("app").has("appSecretHash"));
        assertFalse(published.path("app").has("defaultAiProviderCode"));
        assertNotEquals(0, request(post("/public/purchase-orders"),
                "{\"pageSlug\":\"draft\",\"userId\":123}", null).path("code").asInt());
        ok(patch(pagePath + "/status"), "{\"status\":\"DRAFT\"}", admin);
        JsonNode draft = ok(get(productPath), null, admin);
        assertFalse(draft.path("identityLocked").asBoolean());
        assertFalse(draft.path("appTransferAllowed").asBoolean());
        assertNotEquals(0, request(put(productPath),
                "{\"productName\":\"草稿商品\",\"productType\":\"AI_CREDITS\"}", admin).path("code").asInt());
        JsonNode renamed = ok(put(productPath),
                "{\"productName\":\"草稿商品\",\"productCode\":\"new-code\",\"productType\":\"FEATURE\",\"subtypeId\":12}", admin);
        assertEquals("FEATURE", renamed.path("productType").asText());
        assertEquals(12, renamed.path("subtypeId").asInt());
        assertEquals("new-code", renamed.path("productCode").asText());
        assertEquals("new-plan", ok(put(planPath),
                "{\"planCode\":\"new-plan\",\"planName\":\"草稿方案\",\"priceCents\":1900}", admin).path("planCode").asText());
        JsonNode updatedPage = ok(get(pagePath), null, admin);
        assertEquals("new-code", updatedPage.path("defaultProductCode").asText());
        assertEquals("new-plan", updatedPage.path("defaultPlanCode").asText());
        assertNotEquals(0, request(put(productPath),
                "{\"productName\":\"草稿商品\",\"appId\":\"draft-target\"}", admin).path("code").asInt());
        page.remove("defaultProductCode");
        page.remove("defaultPlanCode");
        ok(put(pagePath), page.toString(), admin);
        assertTrue(ok(get(productPath), null, admin).path("appTransferAllowed").asBoolean());
        ok(put(productPath), "{\"productName\":\"草稿商品\",\"appId\":\"draft-target\"}", admin);
        assertEquals("draft-target", ok(get(productPath), null, admin).path("plans").get(0).path("appId").asText());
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

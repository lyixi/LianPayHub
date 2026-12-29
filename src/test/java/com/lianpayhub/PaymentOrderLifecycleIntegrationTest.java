package com.lianpayhub;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.domain.payment.PayChannel;
import com.lianpayhub.domain.payment.PayStatus;
import com.lianpayhub.domain.payment.PaymentOrder;
import com.lianpayhub.repository.PaymentOrderRepository;
import com.lianpayhub.service.payment.PaymentService;
import com.lianpayhub.service.payment.ChannelOrderResult;
import com.lianpayhub.service.payment.PaymentCallbackResult;
import com.lianpayhub.service.payment.PaymentChannelContext;
import com.lianpayhub.service.payment.PaymentChannelConfigService;
import com.lianpayhub.service.payment.ShopPaymentReconciliationScheduler;
import com.lianpayhub.service.payment.provider.AlipayPaymentProvider;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
        "lianpayhub.security.jwt-secret=test-jwt-secret-for-order-lifecycle-test",
        "lianpayhub.security.api-auth-enabled=false",
        "lianpayhub.admin.default-username=admin",
        "lianpayhub.admin.default-password=admin123456",
        "lianpayhub.payment.order-expire-minutes=30"
})
@AutoConfigureMockMvc
public class PaymentOrderLifecycleIntegrationTest {

    private static final String APP_ID = "lifecycle-device-app";
    private static final String EXPIRED_APP_ID = "lifecycle-expired-device-app";
    private static final String DEVICE_CODE = "lifecycle-device-001";
    private static final String EXPIRED_DEVICE_CODE = "lifecycle-expired-device-001";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PaymentOrderRepository paymentOrderRepository;

    @Autowired
    private PaymentService paymentService;

    @MockitoSpyBean
    private AlipayPaymentProvider alipay;

    @Autowired
    private PaymentChannelConfigService channelConfigs;

    @Test
    public void channelQueryReleasesTheDatabaseTransactionBeforeCallingTheProvider() {
        PaymentOrder order = createAlipayShopFixture("READ-ONLY-CHANNEL", 987654327L);
        doAnswer(invocation -> {
            assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
            return channelResult(order, "read-only-trade", 990);
        }).when(alipay).queryOrder(any(PaymentChannelContext.class), eq(order.getOrderNo()), isNull());
        assertTrue(paymentService.queryChannelOrder(order.getId()).isSuccess());
        assertEquals(PayStatus.PENDING, paymentService.publicOrder(order.getOrderNo()).getPayStatus());
    }

    @Test
    public void scheduledReconciliationRetriesOnIntervalAndRecordsSystemFulfillment() {
        PaymentOrder order = createAlipayShopFixture("SCHEDULED-SHOP", 987654326L);
        jdbc.update("update payment_order set expire_at = ? where id = ?",
                LocalDateTime.now().minusMinutes(2), order.getId());
        paymentService.closeExpiredOrders();
        doReturn(new ChannelOrderResult(true, true, null, "WAIT_BUYER_PAY", null, Collections.emptyMap()),
                channelResult(order, "scheduled-trade", 990))
                .when(alipay).queryOrder(any(PaymentChannelContext.class), eq(order.getOrderNo()), isNull());
        ShopPaymentReconciliationScheduler scheduler =
                new ShopPaymentReconciliationScheduler(paymentOrderRepository, paymentService);
        scheduler.reconcileExpiredOrders();
        scheduler.reconcileExpiredOrders();
        verify(alipay, times(1)).queryOrder(any(PaymentChannelContext.class), eq(order.getOrderNo()), isNull());
        assertEquals(PayStatus.CANCELLED, paymentService.publicOrder(order.getOrderNo()).getPayStatus());

        jdbc.update("update payment_order set last_reconcile_at = ? where id = ?",
                LocalDateTime.now().minusMinutes(16), order.getId());
        scheduler.reconcileExpiredOrders();
        assertEquals(PayStatus.PAID, paymentService.publicOrder(order.getOrderNo()).getPayStatus());
        assertEquals(1, jdbc.queryForObject("select count(*) from payment_event_log "
                + "where order_id = ? and event_type = 'PAYMENT_SUCCESS' and operator_type = 'SYSTEM'",
                Integer.class, order.getId()).intValue());
    }

    @Test
    public void lateCallbackAndConcurrentReconciliationFulfillAnExpiredShopOrderOnce() throws Exception {
        PaymentOrder order = createAlipayShopFixture("LATE-SHOP", 987654323L);
        paymentService.closeExpiredOrders();
        assertEquals(PayStatus.CANCELLED, paymentService.publicOrder(order.getOrderNo()).getPayStatus());
        String payload = "out_trade_no=" + order.getOrderNo();
        PaymentCallbackResult callback = new PaymentCallbackResult(
                true, order.getOrderNo(), "late-trade", "late-trade", payload, 990);
        doReturn(callback).when(alipay).parseCallback(any(PaymentChannelContext.class), eq(payload));
        CountDownLatch querying = new CountDownLatch(1);
        CountDownLatch releaseQuery = new CountDownLatch(1);
        doAnswer(invocation -> {
            querying.countDown();
            assertTrue(releaseQuery.await(5, TimeUnit.SECONDS));
            return channelResult(order, "late-trade", 990);
        }).when(alipay).queryOrder(any(PaymentChannelContext.class), eq(order.getOrderNo()), isNull());
        FutureTask<Boolean> reconciliation = new FutureTask<>(
                () -> (Boolean) paymentService.reconcileShopOrder(order.getId(), "admin").get("fulfilled"));
        new Thread(reconciliation, "payment-reconciliation-test").start();
        try {
            assertTrue(querying.await(5, TimeUnit.SECONDS));
            assertTrue(paymentService.handlePaymentNotify(PayChannel.ALIPAY, payload).processed());
        } finally {
            releaseQuery.countDown();
        }
        assertFalse(reconciliation.get(5, TimeUnit.SECONDS));
        assertFalse(paymentService.handlePaymentNotify(PayChannel.ALIPAY, payload).processed());
        PaymentOrder paid = paymentService.publicOrder(order.getOrderNo());
        assertEquals(PayStatus.PAID, paid.getPayStatus());
        assertNull(paid.getClosedAt());
        assertEquals(1, jdbc.queryForObject("select count(*) from ai_point_purchase_batch where order_id = ?",
                Integer.class, order.getId()).intValue());
    }

    @Test
    public void reconciliationRejectsAmountMismatchAndRecoversMatchingPayment() throws Exception {
        PaymentOrder order = createAlipayShopFixture("QUERY-SHOP", 987654324L);
        String url = "/admin/api/orders/" + order.getId() + "/reconcile";
        String token = adminToken();
        doReturn(channelResult(order, "query-trade", 991), channelResult(order, "query-trade", 990))
                .when(alipay).queryOrder(any(PaymentChannelContext.class), eq(order.getOrderNo()), isNull());
        postCode(url, token, "{}", 409);
        assertEquals(PayStatus.PENDING, paymentService.publicOrder(order.getOrderNo()).getPayStatus());
        assertTrue(postOk(url, token, "{}").at("/data/fulfilled").asBoolean());
        assertFalse(postOk(url, token, "{}").at("/data/fulfilled").asBoolean());
        assertEquals(PayStatus.PAID, paymentService.publicOrder(order.getOrderNo()).getPayStatus());
        assertEquals(1, jdbc.queryForObject("select count(*) from ai_point_purchase_batch where order_id = ?",
                Integer.class, order.getId()).intValue());
    }

    @Test
    public void administratorCloseReasonCannotMakeAnOrderRecoverable() throws Exception {
        PaymentOrder order = createAlipayShopFixture("ADMIN-CLOSED-SHOP", 987654325L);
        paymentService.closeOrderByAdmin(order.getId(), "订单超时自动关闭", "admin");
        String payload = "out_trade_no=" + order.getOrderNo();
        doReturn(new PaymentCallbackResult(true, order.getOrderNo(), "admin-closed-trade",
                "admin-closed-trade", payload, 990))
                .when(alipay).parseCallback(any(PaymentChannelContext.class), eq(payload));
        postCode("/admin/api/orders/" + order.getId() + "/reconcile", adminToken(), "{}", 409);
        postCode("/api/payment/notify/ALIPAY", null, "{\"payload\":\"" + payload + "\"}", 409);
        assertEquals(PayStatus.CANCELLED, paymentService.publicOrder(order.getOrderNo()).getPayStatus());
    }

    private PaymentOrder createAlipayShopFixture(String number, long userId) {
        String appId = number.toLowerCase(java.util.Locale.ROOT);
        if (!channelConfigs.findByAppAndChannel(appId, PayChannel.ALIPAY).isPresent()) {
            channelConfigs.create(null, PayChannel.ALIPAY, "alipay", null, "test", null, null, null);
        }
        LocalDateTime now = LocalDateTime.now();
        PaymentOrder order = PaymentOrder.manual(appId, userId, 0L, number, 990, 20, null, now.plusHours(1));
        order.useOnlineShopChannel(PayChannel.ALIPAY, "alipay",
                "LATE-SHOP".equals(number) ? now.minusMinutes(1) : now.plusHours(1));
        order = paymentOrderRepository.save(order);
        jdbc.update("update payment_order set shop_plan_id = ? where id = ?", 123L, order.getId());
        return order;
    }

    private ChannelOrderResult channelResult(PaymentOrder order, String tradeNo, int amount) {
        return new ChannelOrderResult(true, true, tradeNo, "TRADE_SUCCESS", null, Collections.emptyMap(),
                order.getOrderNo(), amount);
    }

    @Test
    public void pendingOrderCanBeClosedAndThenRejectsPaymentAndRefund() throws Exception {
        String token = adminToken();
        createApp(token, APP_ID);
        Long packageId = createPackage(token, APP_ID);
        Long deviceId = registerDevice(APP_ID, DEVICE_CODE);
        JsonNode order = createOrder(APP_ID, deviceId, packageId);
        Long orderId = findOrderId(APP_ID, text(order, "/data/orderNo"));
        assertFalse(text(getOk("/admin/api/orders/" + orderId, token), "/data/expireAt").isEmpty());

        postOk("/admin/api/orders/" + orderId + "/close", token, "{\"reason\":\"用户取消支付\"}");
        JsonNode closed = getOk("/admin/api/orders/" + orderId, token);
        assertEquals("CANCELLED", text(closed, "/data/payStatus"));
        assertEquals("用户取消支付", text(closed, "/data/closeReason"));
        assertFalse(text(closed, "/data/closedAt").isEmpty());

        postCode("/admin/api/orders/" + orderId + "/mark-paid", token,
                "{\"tradeNo\":\"LATE-MANUAL-TRADE\"}", 409);
        postCode("/api/payment/notify/AGGREGATE", null,
                "{\"payload\":\"verified=true&orderNo=" + text(order, "/data/orderNo")
                        + "&tradeNo=LATE-CALLBACK&status=SUCCESS\"}", 409);
        postCode("/admin/api/refunds", token,
                "{\"orderId\":" + orderId + ",\"amountCents\":100,\"reason\":\"closed order refund\"}", 409);

        JsonNode eventLogs = getOk("/admin/api/logs/payment-events", token,
                "appId", APP_ID, "orderId", String.valueOf(orderId), "size", "20");
        assertTrue(eventLogs.toString().contains("ORDER_CLOSED"));
    }

    @Test
    public void manualShopOrderOnlyGrantsOnceUsingPurchasedDuration() {
        Long userId = 987654321L;
        String appId = "manual-shop-test";
        PaymentOrder order = paymentOrderRepository.save(PaymentOrder.manual(
                appId, userId, 0L, "MANUAL-SHOP-LIFECYCLE", 1200, null, 30,
                LocalDateTime.now().plusHours(1)));
        org.junit.jupiter.api.Assertions.assertThrows(com.lianpayhub.common.error.BusinessException.class,
                () -> paymentService.markPaidForTest(order.getOrderNo(), "debug"));
        paymentService.markPaidByAdmin(order.getId(), "manual-1", "1");
        LocalDateTime expires = memberService.getUserMemberStatus(appId, userId).getExpireAt();
        assertTrue(expires.isAfter(LocalDateTime.now().plusDays(29)));
        paymentService.markPaidByAdmin(order.getId(), "manual-2", "1");
        assertEquals(expires, memberService.getUserMemberStatus(appId, userId).getExpireAt());
        assertEquals("manual-1", paymentOrderRepository.findById(order.getId()).get().getTradeNo());
    }

    @Autowired
    private com.lianpayhub.service.member.MemberService memberService;

    @Autowired
    private com.lianpayhub.service.ai.AiPointService pointService;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Test
    public void purchasedPointsExpireAndAreSpentInExpiryOrder() {
        long userId = 987654322L;
        String appId = "manual-shop-test";
        String wallet = "__ACCOUNT__";
        LocalDateTime now = LocalDateTime.now();
        pointService.grantPurchasedPoints(userId, appId, wallet, 10, 99001L, now.plusDays(2));
        pointService.grantPurchasedPoints(userId, appId, wallet, 20, 99002L, now.plusDays(1));
        pointService.grantPurchasedPoints(userId, appId, wallet, 20, 99002L, now.plusDays(1));
        pointService.adjust(userId, appId, new java.math.BigDecimal("-5.125"), "manual-batch-test", "integration test");
        assertEquals(0, new java.math.BigDecimal("14.875").compareTo(jdbc.queryForObject(
                "select remaining_points from ai_point_purchase_batch where order_id = 99002", java.math.BigDecimal.class)));
        jdbc.update("update ai_point_purchase_batch set expires_at = ? where order_id = 99002", now.minusDays(1));
        assertEquals(0, new java.math.BigDecimal("10").compareTo(pointService.balance(userId, appId)));
        pointService.adjust(userId, appId, new java.math.BigDecimal("-0.5"), "manual-batch-after-expiry", "integration test");
        assertEquals(0, new java.math.BigDecimal("9.5").compareTo(pointService.balance(userId, appId)));
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from ai_point_ledger where user_id = ? and entry_type = 'EXPIRE'", Integer.class, userId).intValue());
    }

    @Test
    public void expiredPendingOrdersCanBeClosedInBatch() throws Exception {
        String token = adminToken();
        createApp(token, EXPIRED_APP_ID);
        Long packageId = createPackage(token, EXPIRED_APP_ID);
        Long deviceId = registerDevice(EXPIRED_APP_ID, EXPIRED_DEVICE_CODE);

        PaymentOrder expired = paymentOrderRepository.save(new PaymentOrder(
                EXPIRED_APP_ID,
                null,
                deviceId,
                packageId,
                "LIFECYCLE-EXPIRED-001",
                990,
                PayChannel.OTHER,
                "other",
                LocalDateTime.now().minusMinutes(5)
        ));

        int closedCount = paymentService.closeExpiredOrders();
        assertEquals(1, closedCount);
        PaymentOrder closed = paymentOrderRepository.findById(expired.getId()).get();
        assertEquals(PayStatus.CANCELLED, closed.getPayStatus());
        assertEquals("订单超时自动关闭", closed.getCloseReason());
    }

    private String adminToken() throws Exception {
        JsonNode response = postOk("/admin/api/auth/login", null,
                "{\"username\":\"admin\",\"password\":\"admin123456\"}");
        return text(response, "/data/token");
    }

    private void createApp(String token, String appId) throws Exception {
        postOk("/admin/api/apps", token,
                "{\"appId\":\"" + appId + "\",\"appName\":\"Lifecycle Device App\",\"appType\":\"DEVICE_ONLY\","
                        + "\"needMobileLogin\":false,\"needDeviceVip\":true}");
    }

    private Long createPackage(String token, String appId) throws Exception {
        JsonNode response = postOk("/admin/api/packages", token,
                "{\"appId\":\"" + appId + "\",\"packageName\":\"Lifecycle Month\",\"packageType\":\"MEMBERSHIP\","
                        + "\"priceCents\":990,\"durationDays\":30,\"benefitsText\":\"lifecycle\"}");
        return longValue(response, "/data/id");
    }

    private Long registerDevice(String appId, String deviceCode) throws Exception {
        JsonNode response = postOk("/api/device/register", null,
                "{\"appId\":\"" + appId + "\",\"deviceCode\":\"" + deviceCode + "\",\"deviceName\":\"Lifecycle Device\"}");
        return longValue(response, "/data/id");
    }

    private JsonNode createOrder(String appId, Long deviceId, Long packageId) throws Exception {
        return postOk("/api/payment/create-order", null,
                "{\"appId\":\"" + appId + "\",\"deviceId\":" + deviceId
                        + ",\"packageId\":" + packageId + ",\"payChannel\":\"AGGREGATE\"}");
    }

    private Long findOrderId(String appId, String orderNo) throws Exception {
        JsonNode orders = getOk("/admin/api/orders", adminToken(), "appId", appId, "size", "100");
        for (JsonNode item : orders.path("data").path("content")) {
            if (orderNo.equals(item.path("orderNo").asText())) {
                return item.path("id").asLong();
            }
        }
        throw new AssertionError("Order not found: " + orderNo);
    }

    private JsonNode getOk(String path, String token, String... params) throws Exception {
        MockHttpServletRequestBuilder builder = get(path);
        for (int i = 0; i < params.length; i += 2) {
            builder.param(params[i], params[i + 1]);
        }
        return apiOk(requestJson(builder, token, null, 200));
    }

    private JsonNode postOk(String path, String token, String json) throws Exception {
        return apiOk(requestJson(post(path), token, json, 200));
    }

    private JsonNode postCode(String path, String token, String json, int code) throws Exception {
        JsonNode response = requestJson(post(path), token, json, 200);
        assertCode(response, code);
        return response;
    }

    private JsonNode requestJson(MockHttpServletRequestBuilder builder, String token, String json,
                                 int expectedHttpStatus) throws Exception {
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (json != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        MvcResult result = mockMvc.perform(builder)
                .andExpect(status().is(expectedHttpStatus))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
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

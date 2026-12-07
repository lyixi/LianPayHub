package com.lianpayhub.web.api;

import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.app.AppInfo;
import com.lianpayhub.domain.app.AppType;
import com.lianpayhub.domain.payment.PayChannel;
import com.lianpayhub.domain.payment.PayMode;
import com.lianpayhub.domain.payment.PaymentOrder;
import com.lianpayhub.domain.product.*;
import com.lianpayhub.domain.purchase.PurchasePageStatus;
import com.lianpayhub.domain.user.BindingStatus;
import com.lianpayhub.domain.user.UserInfo;
import com.lianpayhub.repository.*;
import com.lianpayhub.security.AppUserPrincipal;
import com.lianpayhub.service.ai.AiPointService;
import com.lianpayhub.service.app.AppService;
import com.lianpayhub.service.member.MemberService;
import com.lianpayhub.service.payment.PaymentService;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import javax.servlet.http.HttpServletResponse;
import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
public class AccountPurchaseController {
    private final JdbcTemplate jdbc;
    private final AppService apps;
    private final UserInfoRepository users;
    private final UserAppBindingRepository bindings;
    private final ProductInfoRepository products;
    private final ProductPlanRepository plans;
    private final PurchasePageConfigRepository pages;
    private final PaymentService payments;
    private final MemberService members;
    private final AiPointService points;
    private final PaymentOrderRepository orders;

    public AccountPurchaseController(JdbcTemplate jdbc, AppService apps, UserInfoRepository users,
            UserAppBindingRepository bindings, ProductInfoRepository products, ProductPlanRepository plans,
            PurchasePageConfigRepository pages, PaymentService payments, MemberService members, AiPointService points,
            PaymentOrderRepository orders) {
        this.jdbc = jdbc;
        this.apps = apps;
        this.users = users;
        this.bindings = bindings;
        this.products = products;
        this.plans = plans;
        this.pages = pages;
        this.payments = payments;
        this.members = members;
        this.points = points;
        this.orders = orders;
    }

    @PostMapping("/api/purchase/session")
    @Transactional
    public ApiResponse<Map<String, Object>> createSession(@Valid @RequestBody SessionRequest request,
            @AuthenticationPrincipal AppUserPrincipal principal, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        if (principal == null || !request.appId.equals(principal.getAppId())) throw denied();
        accountApp(request.appId, principal.getUserId());
        UserInfo user = users.findById(principal.getUserId()).orElseThrow(this::denied);
        String token = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
        LocalDateTime now = LocalDateTime.now();
        jdbc.update("DELETE FROM purchase_session WHERE expires_at <= ? LIMIT 500", now);
        jdbc.update("INSERT INTO purchase_session (token_hash,app_id,user_id,token_version,expires_at) VALUES (?,?,?,?,?)", hash(token), request.appId, user.getId(),
                user.getTokenVersion(), now.plusMinutes(15));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("url", "/account-purchase/index.html#" + token);
        result.put("expiresIn", 900);
        return ApiResponse.ok(result);
    }

    @GetMapping("/public/account-purchase")
    public ApiResponse<Map<String, Object>> detail(@RequestHeader("X-Purchase-Session") String token,
            HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        Session session = session(token);
        return catalog(session);
    }

    @GetMapping("/api/purchase/catalog")
    public ApiResponse<Map<String, Object>> appCatalog(
            @AuthenticationPrincipal AppUserPrincipal principal, @RequestParam String appId,
            HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return catalog(appSession(principal, appId));
    }

    private ApiResponse<Map<String, Object>> catalog(Session session) {
        AppInfo app = accountApp(session.appId, session.userId);
        Map<String, Object> result = catalogData(app, null, null, false);
        result.put("membership", members.getUserMemberStatus(session.appId, session.userId));
        result.put("balancePoints", points.balance(session.userId, session.appId));
        return ApiResponse.ok(result);
    }

    @GetMapping("/admin/account-purchase/preview")
    public ApiResponse<Map<String, Object>> preview(@RequestParam String appId,
            @RequestParam(required = false) Long pageId, @RequestParam(required = false) Long productId,
            HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return ApiResponse.ok(catalogData(apps.requireApp(appId), pageId, productId, true));
    }

    private Map<String, Object> catalogData(AppInfo app, Long pageId, Long productId, boolean preview) {
        String appId = app.getAppId();
        Map<Long, ProductInfo> offered = products.findByAppIdOrderBySortOrderAscIdAsc(appId).stream()
                .filter(product -> productId == null || productId.equals(product.getId()))
                .filter(product -> preview || offered(app, product))
                .collect(Collectors.toMap(ProductInfo::getId, product -> product));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("appName", app.getAppName());
        pages.findByAppIdOrderByIdDesc(appId).stream()
                .filter(page -> pageId == null ? page.getStatus() == PurchasePageStatus.PUBLISHED : pageId.equals(page.getId()))
                .findFirst().ifPresent(page -> {
                    result.put("title", page.getTitle());
                    result.put("subtitle", page.getSubtitle());
                });
        result.put("pointValidityDays", app.getPointValidityDays());
        result.put("onlinePaymentChannels", payments.shopChannels(appId));
        result.put("plans", plans.findByAppIdOrderBySortOrderAscIdAsc(appId).stream()
                .filter(plan -> preview || (plan.getStatus() == ProductPlanStatus.ENABLED && plan.getPriceCents() > 0))
                .filter(plan -> offered.containsKey(plan.getProductId())).map(plan -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", plan.getId());
                    row.put("name", plan.getPlanName());
                    row.put("type", offered.get(plan.getProductId()).getProductType());
                    ProductInfo product = offered.get(plan.getProductId());
                    row.put("productId", product.getId());
                    row.put("productName", product.getProductName());
                    row.put("productDescription", product.getDescription());
                    row.put("productBenefits", product.getBenefitsText());
                    row.put("available", offered(app, product) && plan.getStatus() == ProductPlanStatus.ENABLED && plan.getPriceCents() > 0);
                    row.put("priceCents", plan.getPriceCents());
                    row.put("originalPriceCents", plan.getOriginalPriceCents());
                    row.put("durationDays", plan.getDurationDays());
                    row.put("durationMonths", plan.getDurationMonths());
                    row.put("membershipType", plan.getMembershipType());
                    row.put("membershipLevel", plan.getMembershipLevel());
                    row.put("points", plan.getCreditAmount());
                    row.put("benefits", plan.getBenefitsText());
                    return row;
                }).collect(Collectors.toList()));
        return result;
    }

    @PostMapping("/public/account-purchase/orders")
    @Transactional
    public ApiResponse<PublicPaymentOrderResult> order(@RequestHeader("X-Purchase-Session") String token,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody OrderRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return createOrder(session(token), request, key);
    }

    @PostMapping("/api/purchase/orders")
    @Transactional
    public ApiResponse<PublicPaymentOrderResult> createAppOrder(
            @AuthenticationPrincipal AppUserPrincipal principal, @RequestParam String appId,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody OrderRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return createOrder(appSession(principal, appId), request, key);
    }

    private ApiResponse<PublicPaymentOrderResult> createOrder(Session session, OrderRequest request, String key) {
        PaymentOrder existing = existingOrder(session, request.planId, key, PayChannel.OTHER, null);
        if (existing != null) return ApiResponse.ok(new PublicPaymentOrderResult(existing));
        ProductPlan plan = purchasablePlan(session, request.planId);
        return ApiResponse.ok(new PublicPaymentOrderResult(payments.createManualShopOrder(session.appId, session.userId,
                plan, isPoints(plan), key)));
    }

    @PostMapping("/api/purchase/checkout")
    @Transactional
    public ApiResponse<Map<String, Object>> checkout(@AuthenticationPrincipal AppUserPrincipal principal,
            @RequestParam String appId, @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody CheckoutRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return checkout(appSession(principal, appId), request, key);
    }

    @PostMapping("/public/account-purchase/checkout")
    @Transactional
    public ApiResponse<Map<String, Object>> browserCheckout(@RequestHeader("X-Purchase-Session") String token,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody CheckoutRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        if (request.payMode != com.lianpayhub.domain.payment.PayMode.PAGE)
            throw new BusinessException(ErrorCode.BAD_REQUEST, "浏览器仅支持网页支付");
        return checkout(session(token), request, key);
    }

    private ApiResponse<Map<String, Object>> checkout(Session session, CheckoutRequest request, String key) {
        PaymentOrder existing = existingOrder(session, request.planId, key, request.payChannel, request.payMode);
        if (existing != null) return ApiResponse.ok(payments.replayShopCheckout(existing));
        ProductPlan plan = purchasablePlan(session, request.planId);
        return ApiResponse.ok(payments.createOnlineShopOrder(session.appId, session.userId, plan,
                isPoints(plan), request.payChannel, request.payMode, key));
    }

    private PaymentOrder existingOrder(Session session, Long planId, String key, PayChannel channel, PayMode mode) {
        if (key == null) return null;
        if (!key.matches("[A-Za-z0-9_-]{16,64}"))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Idempotency-Key 格式无效");
        // Serialize first use of a key as well as retries that find an existing order.
        if (jdbc.queryForList("select id from user_info where id = ? for update", Long.class, session.userId).isEmpty())
            throw denied();
        PaymentOrder existing = orders.lockShopRequest(session.appId, session.userId, key).orElse(null);
        if (existing != null && (!planId.equals(existing.getShopPlanId())
                || existing.getPayChannel() != channel || existing.getShopPayMode() != mode))
            throw new BusinessException(ErrorCode.CONFLICT, "该幂等键已用于其他购买请求");
        return existing;
    }

    private boolean isPoints(ProductPlan plan) {
        return products.findById(plan.getProductId()).map(product -> product.getProductType() == ProductType.AI_CREDITS)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "商品不可购买"));
    }

    private ProductPlan purchasablePlan(Session session, Long planId) {
        AppInfo app = accountApp(session.appId, session.userId);
        ProductPlan plan = plans.findById(planId)
                .filter(item -> session.appId.equals(item.getAppId()) && item.getStatus() == ProductPlanStatus.ENABLED)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "套餐不可购买"));
        products.findById(plan.getProductId())
                .filter(item -> session.appId.equals(item.getAppId()) && offered(app, item))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "商品不可购买"));
        return plan;
    }

    @GetMapping("/public/account-purchase/orders/{orderNo}")
    public ApiResponse<PublicPaymentOrderResult> status(@RequestHeader("X-Purchase-Session") String token,
            @PathVariable String orderNo, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return orderStatus(session(token), orderNo);
    }

    @GetMapping("/api/purchase/orders/{orderNo}")
    public ApiResponse<PublicPaymentOrderResult> appOrderStatus(
            @AuthenticationPrincipal AppUserPrincipal principal, @RequestParam String appId,
            @PathVariable String orderNo, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return orderStatus(appSession(principal, appId), orderNo);
    }

    private ApiResponse<PublicPaymentOrderResult> orderStatus(Session session, String orderNo) {
        com.lianpayhub.domain.payment.PaymentOrder order = payments.publicOrder(orderNo);
        if (!session.appId.equals(order.getAppId()) || !session.userId.equals(order.getUserId()) || !order.isShopOrder())
            throw new BusinessException(ErrorCode.NOT_FOUND, "订单不存在");
        return ApiResponse.ok(new PublicPaymentOrderResult(order));
    }

    @GetMapping("/public/account-purchase/orders")
    public ApiResponse<Page<PublicPaymentOrderResult>> browserOrders(
            @RequestHeader("X-Purchase-Session") String token,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        Session session = session(token);
        return ApiResponse.ok(payments.manualShopOrders(session.appId, session.userId, page, size)
                .map(PublicPaymentOrderResult::new));
    }

    @GetMapping("/api/purchase/orders")
    public ApiResponse<Page<PublicPaymentOrderResult>> appOrders(
            @AuthenticationPrincipal AppUserPrincipal principal, @RequestParam String appId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        if (principal == null || !appId.equals(principal.getAppId())) throw denied();
        accountApp(appId, principal.getUserId());
        return ApiResponse.ok(payments.manualShopOrders(appId, principal.getUserId(), page, size)
                .map(PublicPaymentOrderResult::new));
    }

    @GetMapping("/api/purchase/point-batches")
    public ApiResponse<List<Map<String, Object>>> pointBatches(
            @AuthenticationPrincipal AppUserPrincipal principal, @RequestParam String appId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        if (principal == null || !appId.equals(principal.getAppId())) throw denied();
        accountApp(appId, principal.getUserId());
        int limit = Math.max(1, Math.min(100, size));
        return ApiResponse.ok(jdbc.query("select b.order_id, o.order_no, b.granted_points, "
                        + "case when b.expires_at <= ? then 0 else b.remaining_points end as remaining_points, b.expires_at "
                        + "from ai_point_purchase_batch b join payment_order o on o.id = b.order_id "
                        + "where b.user_id = ? and b.wallet_id = ? order by b.order_id desc limit ? offset ?",
                (rs, row) -> {
                    Map<String, Object> batch = new LinkedHashMap<>();
                    batch.put("orderNo", rs.getString("order_no"));
                    batch.put("grantedPoints", rs.getBigDecimal("granted_points"));
                    batch.put("remainingPoints", rs.getBigDecimal("remaining_points"));
                    batch.put("expiresAt", rs.getObject("expires_at", LocalDateTime.class));
                    return batch;
                }, LocalDateTime.now(), principal.getUserId(), points.walletId(appId), limit, (long) Math.max(0, page) * limit));
    }

    private Session appSession(AppUserPrincipal principal, String appId) {
        if (principal == null || !appId.equals(principal.getAppId())) throw denied();
        accountApp(appId, principal.getUserId());
        return new Session(appId, principal.getUserId(), null);
    }

    private AppInfo accountApp(String appId, Long userId) {
        AppInfo app = apps.requireEnabledApp(appId);
        if (app.getAppType() == AppType.DEVICE_ONLY || userId == null || !users.findById(userId).filter(UserInfo::isEnabled).isPresent()
                || !bindings.findByUserIdAndAppId(userId, appId).filter(binding -> binding.getStatus() == BindingStatus.ENABLED).isPresent())
            throw denied();
        return app;
    }

    private Session session(String token) {
        if (!token.matches("[a-f0-9]{64}")) throw denied();
        Session session = jdbc.query("SELECT app_id,user_id,token_version FROM purchase_session WHERE token_hash=? AND expires_at>?",
                (rs, row) -> new Session(rs.getString(1), rs.getLong(2), (Long) rs.getObject(3)), hash(token), LocalDateTime.now())
                .stream().findFirst().orElseThrow(this::denied);
        accountApp(session.appId, session.userId);
        UserInfo user = users.findById(session.userId).orElseThrow(this::denied);
        if (!Objects.equals(user.getTokenVersion(), session.version)) throw denied();
        return session;
    }

    private boolean offered(AppInfo app, ProductInfo product) {
        return product.getStatus() == ProductStatus.ENABLED
                && ((app.isVipPurchaseEnabled() && product.getProductType() == ProductType.VIP
                    && product.getFulfillmentType() == FulfillmentType.MEMBERSHIP_DURATION)
                || (app.isPointsPurchaseEnabled() && product.getProductType() == ProductType.AI_CREDITS
                    && product.getFulfillmentType() == FulfillmentType.CREDIT_GRANT));
    }

    private String hash(String token) {
        try {
            byte[] bytes = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            StringBuilder result = new StringBuilder(64);
            for (byte value : bytes) result.append(String.format("%02x", value & 255));
            return result.toString();
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private BusinessException denied() {
        return new BusinessException(ErrorCode.FORBIDDEN, "购买会话无效，请从 APP 重新打开");
    }

    private static class Session {
        final String appId;
        final Long userId;
        final Long version;
        Session(String appId, Long userId, Long version) {
            this.appId = appId;
            this.userId = userId;
            this.version = version;
        }
    }

    public static class SessionRequest {
        @NotBlank @Size(max = 64) public String appId;
    }

    public static class OrderRequest {
        @NotNull public Long planId;
    }

    public static class CheckoutRequest extends OrderRequest {
        @NotNull public com.lianpayhub.domain.payment.PayChannel payChannel;
        @NotNull public com.lianpayhub.domain.payment.PayMode payMode;
    }
}

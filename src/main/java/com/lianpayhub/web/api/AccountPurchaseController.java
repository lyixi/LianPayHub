package com.lianpayhub.web.api;

import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.app.AppInfo;
import com.lianpayhub.domain.app.AppType;
import com.lianpayhub.domain.payment.PayChannel;
import com.lianpayhub.domain.payment.PayMode;
import com.lianpayhub.domain.payment.PayStatus;
import com.lianpayhub.domain.payment.PaymentOrder;
import com.lianpayhub.domain.product.*;
import com.lianpayhub.domain.purchase.PurchasePageStatus;
import com.lianpayhub.domain.user.BindingStatus;
import com.lianpayhub.domain.user.UserInfo;
import com.lianpayhub.repository.*;
import com.lianpayhub.security.AppUserPrincipal;
import com.lianpayhub.service.ai.AiPointService;
import com.lianpayhub.service.ai.AiPointBalanceDetails;
import com.lianpayhub.service.app.AppService;
import com.lianpayhub.service.member.MemberService;
import com.lianpayhub.service.member.MemberStatusResult;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import com.lianpayhub.service.payment.PaymentService;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import javax.servlet.http.HttpServletResponse;
import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestController
public class AccountPurchaseController {
    private static final String POINT_BATCH_ROWS = "select o.order_no, b.granted_points, b.remaining_points, b.expires_at "
            + "from ai_point_purchase_batch b join payment_order o on o.id = b.order_id ";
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
    public ApiResponse<SessionResult> createSession(@Valid @RequestBody SessionRequest request,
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
        return ApiResponse.ok(new SessionResult("/account-purchase/index.html#" + token, 900));
    }

    @GetMapping("/public/account-purchase")
    public ApiResponse<CatalogResult> detail(@RequestHeader(value = "X-Purchase-Session", required = false) String token,
            HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        Session session = session(token);
        return catalog(session);
    }

    @GetMapping("/api/purchase/catalog")
    public ApiResponse<CatalogResult> appCatalog(
            @AuthenticationPrincipal AppUserPrincipal principal, @RequestParam String appId,
            HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return catalog(appSession(principal, appId));
    }

    private ApiResponse<CatalogResult> catalog(Session session) {
        AppInfo app = accountApp(session.appId, session.userId);
        CatalogResult result = catalogData(app, null, null, false);
        result.membership = members.getUserMemberStatus(session.appId, session.userId);
        result.balancePoints = points.balance(session.userId, session.appId);
        result.activeOrders = orders.findLiveShopOrders(session.appId, session.userId,
                        LocalDateTime.now(), org.springframework.data.domain.PageRequest.of(0, 50))
                .stream().map(PublicPaymentOrderResult::new).collect(Collectors.toList());
        result.pendingBrowserOrders = result.activeOrders.stream()
                .filter(order -> order.isCanResume() && (order.getPayMode() == PayMode.PAGE || order.getPayMode() == PayMode.WAP))
                .collect(Collectors.toList());
        return ApiResponse.ok(result);
    }

    @GetMapping("/admin/account-purchase/preview")
    public ApiResponse<CatalogResult> preview(@RequestParam String appId,
            @RequestParam(required = false) Long pageId, @RequestParam(required = false) Long productId,
            @RequestParam(defaultValue = "false") boolean storefront,
            HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return ApiResponse.ok(catalogData(apps.requireApp(appId), pageId, storefront ? null : productId, !storefront));
    }

    private CatalogResult catalogData(AppInfo app, Long pageId, Long productId, boolean preview) {
        String appId = app.getAppId();
        Map<Long, ProductInfo> offered = products.findByAppIdOrderBySortOrderAscIdAsc(appId).stream()
                .filter(product -> productId == null || productId.equals(product.getId()))
                .filter(product -> preview || offered(app, product))
                .collect(Collectors.toMap(ProductInfo::getId, product -> product));
        CatalogResult result = new CatalogResult();
        result.appName = app.getAppName();
        pages.findByAppIdOrderByIdDesc(appId).stream()
                .filter(page -> pageId == null ? page.getStatus() == PurchasePageStatus.PUBLISHED : pageId.equals(page.getId()))
                .findFirst().ifPresent(page -> {
                    result.title = page.getTitle();
                    result.subtitle = page.getSubtitle();
                });
        result.pointValidityDays = app.getPointValidityDays();
        result.manualPaymentInstructions = app.getManualPaymentInstructions();
        result.supportUrl = app.getPurchaseSupportUrl();
        result.independentPointWallet = app.isIndependentPointWallet() || app.isSingleAppAccount();
        result.sharedMembership = app.isSharedMembership();
        result.singleAppAccount = app.isSingleAppAccount();
        result.onlinePaymentChannels = payments.shopChannels(appId);
        result.browserPaymentModes = payments.shopBrowserModes(appId);
        result.plans = plans.findByAppIdOrderBySortOrderAscCreatedAtAscIdAsc(appId).stream()
                .filter(plan -> preview || (plan.getStatus() == ProductPlanStatus.ENABLED && plan.getPriceCents() > 0))
                .filter(plan -> offered.containsKey(plan.getProductId()))
                .sorted(Comparator.comparing((ProductPlan plan) -> offered.get(plan.getProductId()).getSortOrder())
                        .thenComparing(ProductPlan::getProductId))
                .map(plan -> {
                    ProductInfo product = offered.get(plan.getProductId());
                    boolean available = offered(app, product) && plan.getStatus() == ProductPlanStatus.ENABLED && plan.getPriceCents() > 0;
                    return new CatalogPlan(plan, product, available, app.getPointValidityDays());
                }).collect(Collectors.toList());
        return result;
    }

    @PostMapping("/public/account-purchase/orders")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ApiResponse<PublicPaymentOrderResult> order(@RequestHeader(value = "X-Purchase-Session", required = false) String token,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody OrderRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return createOrder(session(token), request, key);
    }

    @PostMapping("/api/purchase/orders")
    @Transactional(isolation = Isolation.READ_COMMITTED)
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
        if (accountApp(session.appId, session.userId).getManualPaymentInstructions() == null)
            throw new BusinessException(ErrorCode.PURCHASE_CHANNEL_UNAVAILABLE);
        ProductPlan plan = purchasablePlan(session, request.planId);
        return ApiResponse.ok(new PublicPaymentOrderResult(payments.createManualShopOrder(session.appId, session.userId,
                plan, isPoints(plan), key)));
    }

    @PostMapping("/api/purchase/checkout")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ApiResponse<ShopCheckoutResult> checkout(@AuthenticationPrincipal AppUserPrincipal principal,
            @RequestParam String appId, @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody CheckoutRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return checkout(appSession(principal, appId), request, key);
    }

    @PostMapping("/public/account-purchase/checkout")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ApiResponse<ShopCheckoutResult> browserCheckout(@RequestHeader(value = "X-Purchase-Session", required = false) String token,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody CheckoutRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        if (request.payMode != PayMode.PAGE && request.payMode != PayMode.WAP)
            throw new BusinessException(ErrorCode.PURCHASE_CHANNEL_UNAVAILABLE);
        return checkout(session(token), request, key);
    }

    private ApiResponse<ShopCheckoutResult> checkout(Session session, CheckoutRequest request, String key) {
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
        PaymentOrder existing = orders.findByAppIdAndUserIdAndShopRequestKey(session.appId, session.userId, key).orElse(null);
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
    public ApiResponse<PublicPaymentOrderResult> status(@RequestHeader(value = "X-Purchase-Session", required = false) String token,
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
        PaymentOrder order = ownedOrder(session, orderNo);
        PurchasePointBatchResult batch = order.getAiCreditAmount() == null ? null
                : jdbc.query(POINT_BATCH_ROWS + "where b.order_id = ? and b.user_id = ?",
                        pointBatchMapper(), order.getId(), session.userId).stream().findFirst().orElse(null);
        return ApiResponse.ok(new PublicPaymentOrderResult(order, batch));
    }

    @PostMapping("/public/account-purchase/orders/{orderNo}/report-payment")
    public ApiResponse<PublicPaymentOrderResult> reportBrowserPayment(
            @RequestHeader(value = "X-Purchase-Session", required = false) String token,
            @PathVariable String orderNo, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        Session session = session(token);
        return ApiResponse.ok(new PublicPaymentOrderResult(payments.reportManualPayment(session.appId, session.userId, orderNo)));
    }

    @PostMapping("/public/account-purchase/orders/{orderNo}/cancel")
    public ApiResponse<PublicPaymentOrderResult> cancelBrowserOrder(
            @RequestHeader(value = "X-Purchase-Session", required = false) String token,
            @PathVariable String orderNo, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        Session session = session(token);
        return ApiResponse.ok(new PublicPaymentOrderResult(payments.cancelManualShopOrder(session.appId, session.userId, orderNo)));
    }

    @PostMapping("/api/purchase/orders/{orderNo}/cancel")
    public ApiResponse<PublicPaymentOrderResult> cancelAppOrder(
            @AuthenticationPrincipal AppUserPrincipal principal, @RequestParam String appId,
            @PathVariable String orderNo, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        Session session = appSession(principal, appId);
        return ApiResponse.ok(new PublicPaymentOrderResult(payments.cancelManualShopOrder(session.appId, session.userId, orderNo)));
    }

    @PostMapping("/api/purchase/orders/{orderNo}/report-payment")
    public ApiResponse<PublicPaymentOrderResult> reportAppPayment(
            @AuthenticationPrincipal AppUserPrincipal principal, @RequestParam String appId,
            @PathVariable String orderNo, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        Session session = appSession(principal, appId);
        return ApiResponse.ok(new PublicPaymentOrderResult(payments.reportManualPayment(session.appId, session.userId, orderNo)));
    }

    @GetMapping("/api/purchase/orders/{orderNo}/payment")
    public ApiResponse<ShopCheckoutResult> appPayment(@AuthenticationPrincipal AppUserPrincipal principal,
            @RequestParam String appId, @PathVariable String orderNo, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return ApiResponse.ok(payments.replayShopCheckout(ownedOrder(appSession(principal, appId), orderNo)));
    }

    @GetMapping("/public/account-purchase/orders/{orderNo}/payment")
    public ApiResponse<ShopCheckoutResult> browserPayment(
            @RequestHeader(value = "X-Purchase-Session", required = false) String token,
            @PathVariable String orderNo, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        PaymentOrder order = ownedOrder(session(token), orderNo);
        if (order.getShopPayMode() != PayMode.PAGE && order.getShopPayMode() != PayMode.WAP)
            throw new BusinessException(ErrorCode.PURCHASE_CHANNEL_UNAVAILABLE);
        return ApiResponse.ok(payments.replayShopCheckout(order));
    }

    private PaymentOrder ownedOrder(Session session, String orderNo) {
        PaymentOrder order = payments.publicOrder(orderNo);
        if (!session.appId.equals(order.getAppId()) || !session.userId.equals(order.getUserId()) || !order.isShopOrder())
            throw new BusinessException(ErrorCode.NOT_FOUND, "订单不存在");
        return order;
    }

    @GetMapping("/public/account-purchase/orders")
    public ApiResponse<Page<PublicPaymentOrderResult>> browserOrders(
            @RequestHeader(value = "X-Purchase-Session", required = false) String token,
            @Parameter(schema = @Schema(allowableValues = {"VIP", "PERMANENT_ACCESS", "AI_CREDITS"}))
            @RequestParam(required = false) ProductType type,
            @RequestParam(required = false) PayStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return purchaseHistory(session(token), type, status, page, size);
    }

    @GetMapping("/api/purchase/orders")
    public ApiResponse<Page<PublicPaymentOrderResult>> appOrders(
            @AuthenticationPrincipal AppUserPrincipal principal, @RequestParam String appId,
            @Parameter(schema = @Schema(allowableValues = {"VIP", "PERMANENT_ACCESS", "AI_CREDITS"}))
            @RequestParam(required = false) ProductType type,
            @RequestParam(required = false) PayStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return purchaseHistory(appSession(principal, appId), type, status, page, size);
    }

    private ApiResponse<Page<PublicPaymentOrderResult>> purchaseHistory(Session session, ProductType type,
            PayStatus status, int page, int size) {
        if (type != null && !type.isMembership() && type != ProductType.AI_CREDITS)
            throw new BusinessException(ErrorCode.BAD_REQUEST, "商城订单类型无效");
        Boolean pointsOrder = type == null ? null : Boolean.valueOf(type == ProductType.AI_CREDITS);
        Boolean permanent = type == null ? null : Boolean.valueOf(type == ProductType.PERMANENT_ACCESS);
        return ApiResponse.ok(payments.shopOrders(session.appId, session.userId, pointsOrder, permanent, status, page, size)
                .map(PublicPaymentOrderResult::new));
    }

    @GetMapping("/public/account-purchase/point-balances")
    public ApiResponse<AiPointBalanceDetails> pointBalances(
            @RequestHeader(value = "X-Purchase-Session", required = false) String token,
            HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        Session session = session(token);
        return ApiResponse.ok(points.balanceDetails(session.userId, session.appId));
    }

    @GetMapping("/api/purchase/point-batches")
    public ApiResponse<List<PurchasePointBatchResult>> pointBatches(
            @AuthenticationPrincipal AppUserPrincipal principal, @RequestParam String appId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        Session session = appSession(principal, appId);
        int limit = Math.max(1, Math.min(100, size));
        return ApiResponse.ok(jdbc.query(POINT_BATCH_ROWS
                        + "where b.user_id = ? and b.wallet_id = ? order by b.order_id desc limit ? offset ?",
                pointBatchMapper(), session.userId, points.walletId(appId), limit, (long) Math.max(0, page) * limit));
    }

    private RowMapper<PurchasePointBatchResult> pointBatchMapper() {
        LocalDateTime now = LocalDateTime.now();
        return (rs, row) -> {
            LocalDateTime expiresAt = rs.getObject("expires_at", LocalDateTime.class);
            boolean expired = expiresAt != null && !expiresAt.isAfter(now);
            return new PurchasePointBatchResult(rs.getString("order_no"), rs.getBigDecimal("granted_points"),
                    expired ? BigDecimal.ZERO : rs.getBigDecimal("remaining_points"), expiresAt, expired);
        };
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
        if (token == null || !token.matches("[a-f0-9]{64}")) throw expiredSession();
        Session session = jdbc.query("SELECT app_id,user_id,token_version FROM purchase_session WHERE token_hash=? AND expires_at>?",
                (rs, row) -> new Session(rs.getString(1), rs.getLong(2), (Long) rs.getObject(3)), hash(token), LocalDateTime.now())
                .stream().findFirst().orElseThrow(this::expiredSession);
        accountApp(session.appId, session.userId);
        UserInfo user = users.findById(session.userId).orElseThrow(this::denied);
        if (!Objects.equals(user.getTokenVersion(), session.version)) throw expiredSession();
        return session;
    }

    private boolean offered(AppInfo app, ProductInfo product) {
        return product.getStatus() == ProductStatus.ENABLED
                && ((app.isVipPurchaseEnabled() && product.getProductType() == ProductType.VIP
                    && product.getFulfillmentType() == FulfillmentType.MEMBERSHIP_DURATION)
                || (app.isVipPurchaseEnabled() && product.getProductType() == ProductType.PERMANENT_ACCESS)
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

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> invalidPurchaseBody() {
        return ApiResponse.error(ErrorCode.BAD_REQUEST.code(), "购买请求格式无效，请检查请求参数");
    }

    private BusinessException expiredSession() {
        return new BusinessException(ErrorCode.PURCHASE_SESSION_EXPIRED);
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

    public static class SessionResult {
        @Schema(description = "与 API 同源的商城相对路径，保留购买凭证所在的 URL 片段")
        public final String url;
        @Schema(description = "购买凭证有效期，单位为秒", example = "900")
        public final int expiresIn;

        public SessionResult(String url, int expiresIn) {
            this.url = url;
            this.expiresIn = expiresIn;
        }
    }

    public static class CatalogResult {
        public String appName;
        @JsonInclude(JsonInclude.Include.NON_NULL) public String title;
        @JsonInclude(JsonInclude.Include.NON_NULL) public String subtitle;
        public int pointValidityDays;
        public List<PayChannel> onlinePaymentChannels;
        public List<PayMode> browserPaymentModes;
        public List<CatalogPlan> plans;
        public boolean independentPointWallet;
        public boolean sharedMembership;
        public boolean singleAppAccount;
        @JsonInclude(JsonInclude.Include.NON_NULL) public String manualPaymentInstructions;
        @JsonInclude(JsonInclude.Include.NON_NULL) public String supportUrl;
        @JsonInclude(JsonInclude.Include.NON_NULL) public List<PublicPaymentOrderResult> pendingBrowserOrders;
        @JsonInclude(JsonInclude.Include.NON_NULL) public List<PublicPaymentOrderResult> activeOrders;
        @JsonInclude(JsonInclude.Include.NON_NULL) public MemberStatusResult membership;
        @JsonInclude(JsonInclude.Include.NON_NULL) public BigDecimal balancePoints;
    }

    public static class CatalogPlan {
        public final Long id;
        public final String name;
        public final ProductType type;
        public final Long productId;
        public final Integer subtypeId;
        public final String productName;
        public final String productDescription;
        public final String productBenefits;
        public final String displayGroup;
        public final Integer productPurchaseLimit;
        public final Integer purchaseLimit;
        public final boolean available;
        public final Integer priceCents;
        public final Integer originalPriceCents;
        public final Integer durationDays;
        public final Integer durationMonths;
        public final String membershipType;
        public final Integer membershipLevel;
        public final Integer points;
        public final PointValidityUnit pointValidityUnit;
        public final Integer pointValidityAmount;
        public final String badgeText;
        public final String benefits;

        public CatalogPlan(ProductPlan plan, ProductInfo product, boolean available, int appPointValidityDays) {
            this.id = plan.getId();
            this.name = plan.getPlanName();
            this.type = product.getProductType();
            this.productId = product.getId();
            this.subtypeId = product.getSubtypeId();
            this.productName = product.getProductName();
            this.productDescription = product.getDescription();
            this.productBenefits = product.getBenefitsText();
            this.displayGroup = product.getDisplayGroup();
            this.productPurchaseLimit = product.getPurchaseLimit();
            this.purchaseLimit = plan.getPurchaseLimit();
            this.available = available;
            this.priceCents = plan.getPriceCents();
            this.originalPriceCents = plan.getOriginalPriceCents();
            this.durationDays = plan.getDurationDays();
            this.durationMonths = plan.getDurationMonths();
            this.membershipType = product.getMembershipType();
            this.membershipLevel = product.getMembershipLevel();
            this.points = plan.getCreditAmount();
            PointValidity validity = type == ProductType.AI_CREDITS ? PointValidity.resolve(plan, product, appPointValidityDays) : null;
            this.pointValidityUnit = validity == null ? null : validity.unit;
            this.pointValidityAmount = validity == null ? null : validity.amount;
            this.badgeText = plan.getBadgeText();
            this.benefits = plan.getBenefitsText();
        }
    }

    public static class SessionRequest {
        @Schema(example = "1003")
        @NotBlank @Size(max = 64) public String appId;
    }

    public static class OrderRequest {
        @NotNull @Positive public Long planId;
    }

    public static class CheckoutRequest extends OrderRequest {
        @NotNull public com.lianpayhub.domain.payment.PayChannel payChannel;
        @NotNull public com.lianpayhub.domain.payment.PayMode payMode;
    }
}

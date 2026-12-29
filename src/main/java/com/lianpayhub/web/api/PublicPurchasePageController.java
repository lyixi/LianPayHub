package com.lianpayhub.web.api;

import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.app.AppInfo;
import com.lianpayhub.domain.app.AppType;
import com.lianpayhub.domain.payment.PaymentOrder;
import com.lianpayhub.domain.purchase.PurchasePageStatus;
import com.lianpayhub.service.security.JwtService;
import com.lianpayhub.service.security.PurchaseSessionService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.ResponseCookie;
import com.lianpayhub.domain.device.DeviceInfo;
import com.lianpayhub.domain.payment.PayChannel;
import com.lianpayhub.domain.product.ProductInfo;
import com.lianpayhub.domain.product.ProductPlan;
import com.lianpayhub.domain.product.ProductPlanStatus;
import com.lianpayhub.domain.product.ProductStatus;
import com.lianpayhub.domain.product.ProductType;
import com.lianpayhub.domain.purchase.PurchasePageConfig;
import com.lianpayhub.repository.ProductInfoRepository;
import com.lianpayhub.repository.ProductPlanRepository;
import com.lianpayhub.repository.PurchasePageConfigRepository;
import com.lianpayhub.service.app.AppService;
import com.lianpayhub.service.device.DeviceService;
import com.lianpayhub.service.payment.CreateOrderCommand;
import com.lianpayhub.service.payment.CreateOrderResult;
import com.lianpayhub.service.payment.PaymentService;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

@Controller
public class PublicPurchasePageController {
    private final PurchasePageConfigRepository purchasePageConfigRepository;
    private final ProductInfoRepository productInfoRepository;
    private final ProductPlanRepository productPlanRepository;
    private final AppService appService;
    private final PaymentService paymentService;
    private final DeviceService deviceService;
    private final PurchaseSessionService sessions;
    private final JwtService jwt;
    private final boolean secureCookie;

    public PublicPurchasePageController(PurchasePageConfigRepository purchasePageConfigRepository,
                                        ProductInfoRepository productInfoRepository,
                                        ProductPlanRepository productPlanRepository,
                                        AppService appService, PaymentService paymentService,
                                        DeviceService deviceService, PurchaseSessionService sessions, JwtService jwt,
                                        org.springframework.core.env.Environment environment) {
        this.sessions = sessions;
        this.jwt = jwt;
        this.secureCookie = environment.acceptsProfiles(org.springframework.core.env.Profiles.of("prod"));
        this.purchasePageConfigRepository = purchasePageConfigRepository;
        this.productInfoRepository = productInfoRepository;
        this.productPlanRepository = productPlanRepository;
        this.appService = appService;
        this.paymentService = paymentService;
        this.deviceService = deviceService;
    }

    @GetMapping("/p/{slug}")
    public String page() {
        return "forward:/purchase-ui/index.html";
    }

    @GetMapping("/public/purchase-pages/{slug}")
    @ResponseBody
    public ApiResponse<PublicPurchasePageResult> detail(@PathVariable String slug) {
        PurchasePageConfig page = purchasePageConfigRepository.findByPageSlug(slug)
                .filter(item -> item.getStatus() == PurchasePageStatus.PUBLISHED)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "购买页不存在"));
        AppInfo app = appService.requireEnabledApp(page.getAppId());
        List<ProductInfo> products = productInfoRepository.findByAppIdOrderBySortOrderAscIdAsc(page.getAppId())
                .stream().filter(this::available).collect(Collectors.toList());
        Set<Long> productIds = products.stream().map(ProductInfo::getId).collect(Collectors.toSet());
        List<ProductPlan> plans = productPlanRepository.findByAppIdOrderBySortOrderAscCreatedAtAscIdAsc(page.getAppId())
                .stream().filter(plan -> productIds.contains(plan.getProductId()) && plan.getStatus() == ProductPlanStatus.ENABLED)
                .collect(Collectors.toList());
        java.util.List<PayChannel> payChannels = paymentService.listEnabledPayChannels();
        return ApiResponse.ok(new PublicPurchasePageResult(page, app, products, plans, payChannels));
    }

    @PostMapping("/public/purchase-orders")
    @ResponseBody
    public ApiResponse<CreateOrderResult> createOrder(@RequestBody CreatePublicPurchaseOrderRequest request,
            @RequestHeader(value = "X-Purchase-Session", required = false) String token, HttpServletResponse response) {
        PurchasePageConfig page = purchasePageConfigRepository.findByPageSlug(request.pageSlug())
                .filter(item -> item.getStatus() == PurchasePageStatus.PUBLISHED)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "购买页不存在"));
        AppInfo app = appService.requireEnabledApp(page.getAppId());
        Long userId = null;
        if (app.getAppType() == AppType.DEVICE_ONLY) {
            if (request.userId() != null || request.deviceCode() == null || request.deviceCode().trim().isEmpty())
                throw new BusinessException(ErrorCode.BAD_REQUEST, "设备购买须提供设备码");
        } else {
            PurchaseSessionService.Session session = sessions.session(token);
            if (!session.appId.equals(page.getAppId())
                    || (request.userId() != null && !session.userId.equals(request.userId())))
                throw new BusinessException(ErrorCode.FORBIDDEN, "购买会话与当前账号或应用不匹配");
            userId = session.userId;
        }
        ProductInfo product = resolveProduct(page.getAppId(), request);
        if (!available(product)) throw new BusinessException(ErrorCode.NOT_FOUND, "商品不可在此购买页购买");
        ProductPlan plan = resolvePlan(product, request);
        if (plan.getStatus() != ProductPlanStatus.ENABLED) throw new BusinessException(ErrorCode.NOT_FOUND, "方案不可购买");
        Long deviceId = null;
        if (app.getAppType() == AppType.DEVICE_ONLY) {
            DeviceInfo device = deviceService.registerOrGet(new com.lianpayhub.service.device.RegisterDeviceCommand(
                    page.getAppId(), request.deviceCode().trim(), null, null, null
            ));
            deviceId = device.getId();
        }
        PayChannel payChannel = request.payChannel() == null ? PayChannel.ALIPAY : request.payChannel();
        Long packageId = plan.getLegacyPackageId();
        if (packageId == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "当前方案尚未绑定旧套餐，暂不能真实下单");
        }
        Integer aiCredits = product.getProductType() == ProductType.AI_CREDITS ? plan.getCreditAmount() : null;
        if (aiCredits != null && userId == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "购买算力点数必须提供用户账号");
        }
        CreateOrderResult result = paymentService.createOrder(new CreateOrderCommand(
                page.getAppId(), userId, deviceId, packageId, payChannel
        ), aiCredits, plan);
        response.setHeader("Cache-Control", "no-store");
        response.addHeader("Set-Cookie", ResponseCookie.from("order_receipt", jwt.issueOrderReceipt(result.getOrderNo()))
                .path("/public/purchase-orders/" + result.getOrderNo()).httpOnly(true).secure(secureCookie)
                .sameSite("Lax").maxAge(1800).build().toString());
        return ApiResponse.ok(result);
    }

    @GetMapping("/public/purchase-orders/{orderNo}")
    @ResponseBody
    public ApiResponse<ReceiptStatus> status(@PathVariable String orderNo,
            @CookieValue(value = "order_receipt", required = false) String receipt, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        if (!jwt.permitsOrderStatus(receipt, orderNo)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "订单不存在");
        }
        return ApiResponse.ok(new ReceiptStatus(paymentService.publicOrder(orderNo)));
    }

    public static final class ReceiptStatus {
        public final String orderNo;
        public final Integer amountCents;
        public final com.lianpayhub.domain.payment.PayStatus payStatus;

        ReceiptStatus(PaymentOrder order) {
            orderNo = order.getOrderNo();
            amountCents = order.getAmountCents();
            payStatus = order.getPayStatus();
        }
    }

    private ProductInfo resolveProduct(String appId, CreatePublicPurchaseOrderRequest request) {
        if (request.productId() != null) {
            ProductInfo product = productInfoRepository.findById(request.productId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "商品不存在"));
            if (!appId.equals(product.getAppId())) throw new BusinessException(ErrorCode.CONFLICT, "商品不属于该购买页");
            return product;
        }
        if (request.productCode() != null && !request.productCode().trim().isEmpty()) {
            ProductInfo product = productInfoRepository.findByAppIdAndProductCode(appId, request.productCode().trim())
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "商品不存在"));
            if (request.productType() != null && !request.productType().trim().isEmpty() && !request.productType().equals(product.getProductType().name())) {
                throw new BusinessException(ErrorCode.CONFLICT, "商品类型不匹配");
            }
            return product;
        }
        if (request.productType() != null && !request.productType().trim().isEmpty()) {
            return productInfoRepository.findByAppIdOrderBySortOrderAscIdAsc(appId).stream()
                    .filter(p -> request.productType().equals(p.getProductType().name()) && available(p))
                    .findFirst()
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "商品不存在"));
        }
        throw new BusinessException(ErrorCode.BAD_REQUEST, "缺少商品信息");
    }

    private ProductPlan resolvePlan(ProductInfo product, CreatePublicPurchaseOrderRequest request) {
        if (request.planId() != null) {
            ProductPlan plan = productPlanRepository.findById(request.planId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "方案不存在"));
            if (!product.getId().equals(plan.getProductId())) throw new BusinessException(ErrorCode.CONFLICT, "方案不属于该商品");
            return plan;
        }
        if (request.planCode() != null && !request.planCode().trim().isEmpty()) {
            return productPlanRepository.findByProductIdAndPlanCode(product.getId(), request.planCode().trim())
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "方案不存在"));
        }
        return productPlanRepository.findByProductIdOrderBySortOrderAscCreatedAtAscIdAsc(product.getId()).stream()
                .filter(plan -> plan.getStatus() == ProductPlanStatus.ENABLED).findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "当前商品没有可购买方案"));
    }

    private boolean available(ProductInfo product) {
        return product.getStatus() == ProductStatus.ENABLED
                && product.getProductType() != ProductType.PERMANENT_ACCESS
                && product.getProductType() != ProductType.METERED_RECHARGE;
    }
}

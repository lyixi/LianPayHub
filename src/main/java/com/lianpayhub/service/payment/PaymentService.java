package com.lianpayhub.service.payment;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.config.PaymentProperties;
import com.lianpayhub.domain.app.AppInfo;
import com.lianpayhub.domain.app.AppType;
import com.lianpayhub.domain.log.PaymentEventLog;
import com.lianpayhub.domain.log.PaymentEventOperatorType;
import com.lianpayhub.domain.log.PaymentEventType;
import com.lianpayhub.domain.member.MemberSubjectType;
import com.lianpayhub.domain.packageinfo.PackageInfo;
import com.lianpayhub.domain.packageinfo.PackageStatus;
import com.lianpayhub.domain.payment.*;
import com.lianpayhub.domain.product.PointValidity;
import com.lianpayhub.domain.product.ProductInfo;
import com.lianpayhub.domain.product.ProductPlan;
import com.lianpayhub.repository.ProductPlanRepository;
import com.lianpayhub.repository.PackageInfoRepository;
import com.lianpayhub.repository.PaymentCallbackLogRepository;
import com.lianpayhub.repository.PaymentEventLogRepository;
import com.lianpayhub.repository.PaymentOrderRepository;
import com.lianpayhub.repository.PaymentRefundRepository;
import com.lianpayhub.service.app.AppService;
import com.lianpayhub.service.member.ActivateMemberCommand;
import com.lianpayhub.service.member.MemberService;
import com.lianpayhub.service.ai.AiPointService;
import com.lianpayhub.web.api.ShopCheckoutResult;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Service
public class PaymentService {
    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entityManager;

    private final PaymentOrderRepository paymentOrderRepository;
    private final PaymentCallbackLogRepository callbackLogRepository;
    private final PaymentEventLogRepository paymentEventLogRepository;
    private final PaymentRefundRepository paymentRefundRepository;
    private final PackageInfoRepository packageInfoRepository;
    private final PaymentProviderRegistry providerRegistry;
    private final PaymentChannelConfigService paymentChannelConfigService;
    private final AppService appService;
    private final MemberService memberService;
    private final PaymentProperties paymentProperties;
    private final AiPointService aiPointService;
    private final com.lianpayhub.repository.ProductInfoRepository products;
    private final ProductPlanRepository productPlans;
    private final TransactionTemplate transactions;
    private final TransactionTemplate channelSnapshotRead;

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PaymentOrder createManualShopOrder(String appId, Long userId,
            com.lianpayhub.domain.product.ProductPlan plan, boolean points, String key) {
        return createShopOrder(appId, userId, plan, points, PayChannel.OTHER, "manual-shop", key, null);
    }

    private PaymentOrder createShopOrder(String appId, Long userId,
            com.lianpayhub.domain.product.ProductPlan plan, boolean points, PayChannel channel, String provider,
            String key, PayMode mode) {
        AppInfo app = appService.requireEnabledApp(appId);
        if (userId != null) memberService.lockUser(userId);
        ProductInfo product = lockProductForPurchase(appId, plan);
        plan = refreshPlanForPurchase(appId, plan);
        if (plan.getPriceCents() == null || plan.getPriceCents() <= 0)
            throw new BusinessException(ErrorCode.BAD_REQUEST, "套餐售价或绑定配置无效");
        if (plan.getLegacyPackageId() != null) packageInfoRepository.findById(plan.getLegacyPackageId())
                .filter(item -> appId.equals(item.getAppId()) && item.getStatus() == PackageStatus.ENABLED)
                .orElseThrow(() -> new BusinessException(ErrorCode.CONFLICT, "关联套餐不可用"));
        reservePurchase(userId, product, plan);
        boolean permanent = product.getProductType() == com.lianpayhub.domain.product.ProductType.PERMANENT_ACCESS;
        String membershipScope = points ? null : memberService.scopeFor(appId);
        if (permanent) {
            if (memberService.hasPermanentMembership(membershipScope, userId, product.getMembershipType()))
                throw new BusinessException(ErrorCode.CONFLICT, "已拥有本商品的永久授权");
            if (paymentOrderRepository.countOpenShopOrders(
                    appId, userId, product.getId(), PayStatus.PENDING, LocalDateTime.now()) > 0)
                throw new BusinessException(ErrorCode.CONFLICT, "已有待支付的永久授权订单");
        }
        Integer amount = points ? plan.getCreditAmount() : plan.getDurationDays();
        if (points != (product.getProductType() == com.lianpayhub.domain.product.ProductType.AI_CREDITS)
                || (!permanent && (amount == null || amount <= 0) && (points || plan.getDurationMonths() == null)))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "套餐权益配置无效");
        PaymentOrder order = paymentOrderRepository.save(PaymentOrder.manual(appId, userId,
                plan.getLegacyPackageId() == null ? 0L : plan.getLegacyPackageId(),
                "LFP" + UUID.randomUUID().toString().replace("-", ""), plan.getPriceCents(),
                points ? amount : null, points ? null : amount, LocalDateTime.now().plusDays(1)));
        order.snapshotPlan(plan, product, points);
        order.setPermanentMembership(permanent);
        order.recordShopRequest(key, mode);
        if (channel != PayChannel.OTHER) {
            order.useOnlineShopChannel(channel, provider, LocalDateTime.now().plusMinutes(orderExpireMinutes()));
        }
        if (points) {
            order.snapshotPointValidity(PointValidity.resolve(plan, product, app.getPointValidityDays()));
            order.setPointWalletId(aiPointService.walletId(appId));
        } else {
            order.setMembershipScope(membershipScope);
        }
        paymentEventLogRepository.save(new PaymentEventLog(appId, order.getId(), PaymentEventType.ORDER_CREATED,
                channel, order.getPayProvider(), order.getAmountCents(), null, PaymentEventOperatorType.SYSTEM,
                null, "{}"));
        return order;
    }

    private ProductInfo lockProductForPurchase(String appId, ProductPlan plan) {
        ProductInfo product = products.findById(plan.getProductId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "商品不存在"));
        entityManager.refresh(product, jakarta.persistence.LockModeType.PESSIMISTIC_READ);
        if (!appId.equals(product.getAppId()) || product.getStatus() != com.lianpayhub.domain.product.ProductStatus.ENABLED
                || product.getProductType() == com.lianpayhub.domain.product.ProductType.METERED_RECHARGE)
            throw new BusinessException(ErrorCode.NOT_FOUND, "商品不可购买");
        return product;
    }

    private ProductPlan refreshPlanForPurchase(String appId, ProductPlan plan) {
        ProductPlan current = productPlans.findById(plan.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "方案不存在"));
        entityManager.refresh(current, jakarta.persistence.LockModeType.PESSIMISTIC_READ);
        if (!appId.equals(current.getAppId()) || current.getStatus() != com.lianpayhub.domain.product.ProductPlanStatus.ENABLED)
            throw new BusinessException(ErrorCode.NOT_FOUND, "方案不可购买");
        return current;
    }

    private void reservePurchase(Long userId, ProductInfo product, ProductPlan plan) {
        if (userId == null) {
            if (product.getPurchaseLimit() != null || plan.getPurchaseLimit() != null)
                throw new BusinessException(ErrorCode.BAD_REQUEST, "限购商品需要登录账号后购买");
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        if (paymentOrderRepository.countLivePlanOrders(product.getAppId(), userId, plan.getId(), now) > 0)
            throw new BusinessException(ErrorCode.PURCHASE_ORDER_PENDING);
        checkPurchaseLimit(product, plan, userId, null, now);
    }

    private void checkPurchaseLimit(ProductInfo product, ProductPlan plan, Long userId, Long excluded, LocalDateTime now) {
        Integer productLimit = product.getPurchaseLimit();
        if (productLimit != null && paymentOrderRepository.countReservedPurchases(
                product.getAppId(), userId, product.getId(), null, excluded, now) >= productLimit)
            throw new BusinessException(ErrorCode.PURCHASE_LIMIT_REACHED, "该商品购买次数已用完，待支付订单也会占用次数");
        Integer planLimit = plan == null ? null : plan.getPurchaseLimit();
        if (planLimit != null && paymentOrderRepository.countReservedPurchases(
                product.getAppId(), userId, product.getId(), plan.getId(), excluded, now) >= planLimit)
            throw new BusinessException(ErrorCode.PURCHASE_LIMIT_REACHED, "该方案购买次数已用完，待支付订单也会占用次数");
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ShopCheckoutResult createOnlineShopOrder(String appId, Long userId,
            com.lianpayhub.domain.product.ProductPlan plan, boolean points, PayChannel channel, PayMode mode, String key) {
        if (channel != PayChannel.ALIPAY) {
            throw new BusinessException(ErrorCode.PURCHASE_CHANNEL_UNAVAILABLE);
        }
        PaymentChannelConfig config = paymentChannelConfigService.findByAppAndChannel(appId, channel)
                .filter(PaymentChannelConfig::isEnabled)
                .orElseThrow(() -> new BusinessException(ErrorCode.PURCHASE_CHANNEL_UNAVAILABLE));
        if (mode == PayMode.WAP && !shopMobileWebEnabled(config)) {
            throw new BusinessException(ErrorCode.PURCHASE_CHANNEL_UNAVAILABLE);
        }
        PaymentProvider provider = providerRegistry.require(channel);
        PaymentOrder order = createShopOrder(appId, userId, plan, points, channel, provider.providerCode(), key, mode);
        PaymentCreateResult payment = provider.createPayment(new PaymentCreateContext(order.getOrderNo(),
                order.getAmountCents(), order.getShopPlanName(), mode, null, config, order.getExpireAt()));
        order.recordShopPaymentParams(writePaymentParams(payment.paymentParams()));
        return new ShopCheckoutResult(order, payment.paymentParams());
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    private String writePaymentParams(Map<String, Object> params) {
        try {
            return objectMapper.writeValueAsString(params);
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new IllegalStateException("支付参数无法保存", ex);
        }
    }

    public ShopCheckoutResult replayShopCheckout(PaymentOrder order) {
        try {
            Map<String, Object> params = order.isPending() && !order.isExpired(LocalDateTime.now()) && order.getShopPaymentParams() != null
                    ? objectMapper.readValue(order.getShopPaymentParams(),
                        new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {})
                    : java.util.Collections.emptyMap();
            return new ShopCheckoutResult(order, params);
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new IllegalStateException("支付参数无法读取", ex);
        }
    }

    public PaymentService(PaymentOrderRepository paymentOrderRepository,
                          PaymentCallbackLogRepository callbackLogRepository,
                          PaymentEventLogRepository paymentEventLogRepository,
                          PaymentRefundRepository paymentRefundRepository,
                          PackageInfoRepository packageInfoRepository,
                          PaymentProviderRegistry providerRegistry,
                          PaymentChannelConfigService paymentChannelConfigService,
                          AppService appService,
                          MemberService memberService,
                          PaymentProperties paymentProperties, AiPointService aiPointService,
                          PlatformTransactionManager transactionManager,
                          com.lianpayhub.repository.ProductInfoRepository products, ProductPlanRepository productPlans) {
        this.paymentOrderRepository = paymentOrderRepository;
        this.callbackLogRepository = callbackLogRepository;
        this.paymentEventLogRepository = paymentEventLogRepository;
        this.paymentRefundRepository = paymentRefundRepository;
        this.packageInfoRepository = packageInfoRepository;
        this.providerRegistry = providerRegistry;
        this.paymentChannelConfigService = paymentChannelConfigService;
        this.appService = appService;
        this.memberService = memberService;
        this.paymentProperties = paymentProperties;
        this.aiPointService = aiPointService;
        this.products = products;
        this.productPlans = productPlans;
        this.transactions = new TransactionTemplate(transactionManager);
        this.transactions.setIsolationLevel(Isolation.READ_COMMITTED.value());
        this.channelSnapshotRead = new TransactionTemplate(transactionManager);
        this.channelSnapshotRead.setReadOnly(true);
    }

    @Transactional
    public CreateOrderResult createOrder(CreateOrderCommand command) {
        return createOrder(command, null);
    }

    @Transactional
    public CreateOrderResult createOrder(CreateOrderCommand command, Integer aiCreditAmount) {
        return createOrder(command, aiCreditAmount, null);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CreateOrderResult createOrder(CreateOrderCommand command, Integer aiCreditAmount,
                                         com.lianpayhub.domain.product.ProductPlan plan) {
        AppInfo app = appService.requireEnabledApp(command.appId());
        PackageInfo packageInfo = packageInfoRepository.findById(command.packageId())
                .filter(item -> item.getAppId().equals(command.appId()))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "套餐不存在"));
        if (packageInfo.getStatus() != PackageStatus.ENABLED) {
            throw new BusinessException(ErrorCode.CONFLICT, "套餐已下架");
        }

        if (app.getAppType() == AppType.DEVICE_ONLY && command.deviceId() == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "设备码会员订单必须提供 deviceId");
        }
        if (app.getAppType() != AppType.DEVICE_ONLY && command.userId() == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "账号会员订单必须提供 userId");
        }

        PayChannel payChannel = resolvePayChannel(command.appId(), command.payChannel());
        PaymentProvider provider = providerRegistry.require(payChannel);
        PaymentChannelConfig channelConfig = paymentChannelConfigService
                .findByAppAndChannel(command.appId(), payChannel)
                .orElse(null);
        if (channelConfig != null && !channelConfig.isEnabled()) {
            throw new BusinessException(ErrorCode.CONFLICT, "支付渠道配置已停用");
        }
        String payProvider = channelConfig == null ? provider.providerCode() : channelConfig.getProviderCode();
        ProductInfo product = null;
        if (plan != null) {
            if (command.userId() != null) memberService.lockUser(command.userId());
            product = lockProductForPurchase(command.appId(), plan);
            plan = refreshPlanForPurchase(command.appId(), plan);
            Integer currentCredits = product.getProductType() == com.lianpayhub.domain.product.ProductType.AI_CREDITS
                    ? plan.getCreditAmount() : null;
            if (!java.util.Objects.equals(aiCreditAmount, currentCredits)
                    || !java.util.Objects.equals(command.packageId(), plan.getLegacyPackageId()))
                throw new BusinessException(ErrorCode.CONFLICT, "方案已更新，请刷新购买页后重试");
            reservePurchase(command.userId(), product, plan);
        }
        String orderNo = "LFP" + UUID.randomUUID().toString().replace("-", "");
        PaymentOrder order = paymentOrderRepository.save(new PaymentOrder(
                command.appId(),
                command.userId(),
                command.deviceId(),
                command.packageId(),
                orderNo,
                packageInfo.getPriceCents(),
                provider.payChannel(),
                payProvider,
                LocalDateTime.now().plusMinutes(orderExpireMinutes()),
                aiCreditAmount
        ));
        if (plan != null) order.recordCatalogPurchase(plan);
        if (aiCreditAmount == null && plan != null && plan.getDurationMonths() != null) {
            order.snapshotMembershipDuration(plan);
        } else if (aiCreditAmount != null && plan != null) {
            order.snapshotPointValidity(PointValidity.resolve(plan, product, app.getPointValidityDays()));
            order.setPointWalletId(aiPointService.walletId(app.getAppId()));
        }
        paymentEventLogRepository.save(new PaymentEventLog(
                order.getAppId(), order.getId(), PaymentEventType.ORDER_CREATED, provider.payChannel(),
                payProvider, order.getAmountCents(), null, PaymentEventOperatorType.SYSTEM,
                null, "{\"orderNo\":\"" + order.getOrderNo() + "\",\"expireAt\":\"" + order.getExpireAt() + "\"}"
        ));
        String runtimeDomain = currentDomain();
        PaymentChannelConfig runtimeChannelConfig = resolveRuntimeDomain(channelConfig, runtimeDomain);
        String runtimeReturnUrl = replaceDomain(command.returnUrl(), runtimeDomain);
        PaymentCreateResult payment = provider.createPayment(new PaymentCreateContext(
                order.getOrderNo(),
                order.getAmountCents(),
                packageInfo.getPackageName(),
                command.payMode(),
                runtimeReturnUrl,
                runtimeChannelConfig
        ));
        return new CreateOrderResult(order.getOrderNo(), order.getAmountCents(),
                enrichPaymentParams(payment.paymentParams(), runtimeChannelConfig, payProvider));
    }

    @Transactional(readOnly = true)
    public List<PayChannel> listEnabledPayChannels() {
        return paymentChannelConfigService.listEnabledChannels().stream()
                .filter(providerRegistry::supports).collect(java.util.stream.Collectors.toList());
    }

    public List<PayChannel> shopChannels(String appId) {
        return paymentChannelConfigService.findByAppAndChannel(appId, PayChannel.ALIPAY)
                .filter(PaymentChannelConfig::isEnabled).isPresent()
                ? java.util.Collections.singletonList(PayChannel.ALIPAY) : java.util.Collections.emptyList();
    }

    public List<PayMode> shopBrowserModes(String appId) {
        return paymentChannelConfigService.findByAppAndChannel(appId, PayChannel.ALIPAY)
                .filter(PaymentChannelConfig::isEnabled)
                .map(config -> shopMobileWebEnabled(config)
                        ? java.util.Arrays.asList(PayMode.PAGE, PayMode.WAP)
                        : java.util.Collections.singletonList(PayMode.PAGE))
                .orElseGet(java.util.Collections::emptyList);
    }

    private boolean shopMobileWebEnabled(PaymentChannelConfig config) {
        try {
            String json = config.getConfigJson();
            if (json == null || json.trim().isEmpty()) return false;
            com.fasterxml.jackson.databind.JsonNode settings = objectMapper.readTree(json);
            return settings != null && settings.path("shopMobileWebEnabled").asBoolean(false);
        } catch (java.io.IOException ex) {
            return false;
        }
    }

    private PayChannel resolvePayChannel(String appId, PayChannel requested) {
        if (requested != null) {
            return requested;
        }
        return PayChannel.ALIPAY;
    }

    private Map<String, Object> enrichPaymentParams(Map<String, Object> paymentParams,
                                                    PaymentChannelConfig channelConfig,
                                                    String payProvider) {
        Map<String, Object> params = new HashMap<>();
        if (paymentParams != null) {
            params.putAll(paymentParams);
        }
        params.put("provider", payProvider);
        params.put("configured", channelConfig != null);
        if (channelConfig != null) {
            params.put("merchantId", channelConfig.getMerchantId());
            params.put("channelAppId", channelConfig.getChannelAppId());
            params.put("notifyUrl", channelConfig.getNotifyUrl());
        }
        return params;
    }

    private PaymentChannelConfig resolveRuntimeDomain(PaymentChannelConfig config, String domain) {
        if (config == null) {
            return null;
        }
        if (domain == null) {
            return config;
        }
        return new PaymentChannelConfig(
                config.getAppId(),
                config.getPayChannel(),
                config.getProviderCode(),
                config.getMerchantId(),
                config.getChannelAppId(),
                replaceDomain(config.getNotifyUrl(), domain),
                replaceDomain(config.getConfigJson(), domain),
                config.getCredentialJson()
        );
    }

    private String replaceDomain(String value, String domain) {
        if (value == null || domain == null) {
            return value;
        }
        return value.replace("${domain}", domain);
    }

    private String currentDomain() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return null;
        }
        HttpServletRequest request = attributes.getRequest();
        String forwardedHost = firstHeader(request, "X-Forwarded-Host", "X-Original-Host");
        String forwardedProto = firstHeader(request, "X-Forwarded-Proto");
        if (forwardedHost != null) {
            return (forwardedProto == null ? request.getScheme() : forwardedProto.split(",")[0].trim()) + "://" + forwardedHost.split(",")[0].trim();
        }
        String scheme = request.getScheme();
        String host = request.getServerName();
        int port = request.getServerPort();
        boolean defaultPort = ("http".equalsIgnoreCase(scheme) && port == 80)
                || ("https".equalsIgnoreCase(scheme) && port == 443);
        return scheme + "://" + host + (defaultPort ? "" : ":" + port);
    }

    private String firstHeader(HttpServletRequest request, String... names) {
        for (String name : names) {
            String value = request.getHeader(name);
            if (value != null && !value.trim().isEmpty()) {
                return value.trim();
            }
        }
        return null;
    }

    @Transactional
    public PaymentOrder reportManualPayment(String appId, Long userId, String orderNo) {
        PaymentOrder order = paymentOrderRepository.lockByOrderNo(orderNo)
                .filter(item -> appId.equals(item.getAppId()) && userId.equals(item.getUserId()) && item.isShopOrder())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "订单不存在"));
        if (order.getManualPaymentReportedAt() != null) return order;
        memberService.lockUser(userId);
        order.reportManualPayment(LocalDateTime.now());
        paymentEventLogRepository.save(new PaymentEventLog(appId, order.getId(), PaymentEventType.MANUAL_PAYMENT_REPORTED,
                PayChannel.OTHER, order.getPayProvider(), null, null, PaymentEventOperatorType.USER,
                userId.toString(), null));
        return order;
    }

    @Transactional
    public PaymentOrder cancelManualShopOrder(String appId, Long userId, String orderNo) {
        PaymentOrder order = paymentOrderRepository.lockByOrderNo(orderNo)
                .filter(item -> appId.equals(item.getAppId()) && userId.equals(item.getUserId()) && item.isShopOrder())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "订单不存在"));
        if (order.getPayStatus() == PayStatus.CANCELLED) return order;
        if (!order.isManualShopOrder() || order.getManualPaymentReportedAt() != null || !order.isPending())
            throw new BusinessException(ErrorCode.CONFLICT, "此订单当前不能取消");
        closePendingOrder(order, PaymentOrder.USER_CANCELLED_REASON, PaymentEventOperatorType.USER, userId.toString());
        return order;
    }

    @Transactional
    public void markPaidForTest(String orderNo, String tradeNo) {
        PaymentOrder order = paymentOrderRepository.lockByOrderNo(orderNo)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "订单不存在"));
        if (order.isShopOrder()) throw new BusinessException(ErrorCode.FORBIDDEN, "商城订单禁止测试标记");
        markPaidManually(order, tradeNo, null);
    }

    @Transactional
    public void markPaidByAdmin(Long orderId, String tradeNo, String operatorId) {
        PaymentOrder order = paymentOrderRepository.lockById(orderId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "订单不存在"));
        markPaidManually(order, tradeNo, operatorId);
    }

    private void markPaidManually(PaymentOrder order, String tradeNo, String operatorId) {
        if (order.isPaid()) {
            return;
        }
        if (order.quotaProductId() != null && order.getUserId() != null) memberService.lockUser(order.getUserId());
        closeIfExpired(order, "订单已过期，不能手动标记支付");
        order.markPaid(tradeNo, tradeNo, "{}");
        paymentEventLogRepository.save(new PaymentEventLog(
                order.getAppId(), order.getId(), PaymentEventType.PAYMENT_SUCCESS, PayChannel.OTHER,
                "manual", order.getAmountCents(), tradeNo, PaymentEventOperatorType.ADMIN,
                operatorId, "{\"manual\":true}"
        ));
        fulfill(order);
        callbackLogRepository.save(new PaymentCallbackLog(
                order.getAppId(), order.getId(), PayChannel.OTHER, "manual", tradeNo, "{}",
                CallbackVerifyStatus.VERIFIED, CallbackProcessStatus.SUCCESS, null
        ));
    }

    private void fulfill(PaymentOrder order) {
        if (hasAiCredits(order)) grantAiCredits(order);
        else memberService.activateOrExtend(new ActivateMemberCommand(
                    order.getMembershipScope() == null ? order.getAppId() : order.getMembershipScope(),
                    order.getDeviceId() == null ? MemberSubjectType.USER : MemberSubjectType.DEVICE,
                    order.getUserId(), order.getDeviceId(), order.getPackageId(),
                    membershipDaysToFulfill(order), order.getId()),
                    order.getMembershipType() == null ? "vip" : order.getMembershipType(),
                    order.getMembershipLevel() == null ? 1 : order.getMembershipLevel(), order.getDurationMonths(),
                    order.isPermanentMembership());
    }

    private Integer membershipDaysToFulfill(PaymentOrder order) {
        if (order.isPermanentMembership()) return null;
        if (order.getDurationMonths() != null) return order.getEffectiveMembershipDurationDays();
        return membershipDuration(order);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PaymentNotifyResult handlePaymentNotify(PayChannel payChannel, String rawPayload) {
        PaymentProvider provider = providerRegistry.require(payChannel);
        PaymentCallbackResult callback = provider.parseCallback(rawPayload);
        if (callback.orderNo() == null || callback.orderNo().trim().isEmpty()) {
            callbackLogRepository.save(new PaymentCallbackLog(
                    "UNKNOWN", null, payChannel, provider.providerCode(), callback.tradeNo(),
                    callback.rawPayload(), CallbackVerifyStatus.FAILED, CallbackProcessStatus.FAILED,
                    "支付回调缺少订单号"
            ));
            throw new BusinessException(ErrorCode.BAD_REQUEST, "支付回调缺少订单号");
        }

        PaymentOrder order = paymentOrderRepository.lockByOrderNo(callback.orderNo())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "订单不存在"));
        if (order.isManualShopOrder() || order.getPayChannel() != payChannel)
            throw new BusinessException(ErrorCode.BAD_REQUEST, "订单与支付渠道不匹配");
        PaymentChannelConfig channelConfig = paymentChannelConfigService.findByAppAndChannel(order.getAppId(), payChannel).orElse(null);
        if (channelConfig != null) {
            callback = provider.parseCallback(new PaymentChannelContext(channelConfig), rawPayload);
        }
        if (!callback.verified() || (payChannel == PayChannel.ALIPAY
                && (!order.getAmountCents().equals(callback.amountCents())
                || !validTradeNo(callback.tradeNo()) || !order.getOrderNo().equals(callback.orderNo())))) {
            callbackLogRepository.save(new PaymentCallbackLog(
                    order.getAppId(), order.getId(), payChannel, provider.providerCode(), callback.tradeNo(),
                    callback.rawPayload(), CallbackVerifyStatus.FAILED, CallbackProcessStatus.FAILED,
                    "支付回调验签失败或支付状态未成功"
            ));
            throw new BusinessException(ErrorCode.BAD_REQUEST, "支付回调验签失败或支付状态未成功");
        }
        if (order.isPaid()) {
            callbackLogRepository.save(new PaymentCallbackLog(
                    order.getAppId(), order.getId(), payChannel, provider.providerCode(), callback.tradeNo(),
                    callback.rawPayload(), CallbackVerifyStatus.VERIFIED, CallbackProcessStatus.IGNORED,
                    "订单已支付，重复回调已忽略"
            ));
            return new PaymentNotifyResult(order.getOrderNo(), callback.tradeNo(), false, "duplicate");
        }
        if (!canConfirmChannelPayment(order)) {
            callbackLogRepository.save(new PaymentCallbackLog(
                    order.getAppId(), order.getId(), payChannel, provider.providerCode(), callback.tradeNo(),
                    callback.rawPayload(), CallbackVerifyStatus.VERIFIED, CallbackProcessStatus.FAILED,
                    "当前订单状态不允许支付成功"
            ));
            throw new BusinessException(ErrorCode.CONFLICT, "当前订单状态不允许支付成功");
        }

        confirmChannelPayment(order, callback.tradeNo(), callback.channelOrderNo(), callback.rawPayload(),
                PaymentEventOperatorType.SYSTEM, null);
        callbackLogRepository.save(new PaymentCallbackLog(
                order.getAppId(), order.getId(), payChannel, provider.providerCode(), callback.tradeNo(),
                callback.rawPayload(), CallbackVerifyStatus.VERIFIED, CallbackProcessStatus.SUCCESS, null
        ));
        return new PaymentNotifyResult(order.getOrderNo(), callback.tradeNo(), true, "success");
    }

    @Transactional
    public void closeOrderByAdmin(Long orderId, String reason, String operatorId) {
        PaymentOrder order = paymentOrderRepository.lockById(orderId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "订单不存在"));
        closePendingOrder(order, safeCloseReason(reason, "管理员关闭"), PaymentEventOperatorType.ADMIN, operatorId);
    }

    @Transactional
    public int closeExpiredOrders() {
        List<PaymentOrder> orders = paymentOrderRepository
                .findTop100ByPayStatusAndExpireAtBeforeAndManualPaymentReportedAtIsNullOrderByExpireAtAsc(
                        PayStatus.PENDING, LocalDateTime.now());
        for (PaymentOrder order : orders) {
            closePendingOrder(order, PaymentOrder.EXPIRED_REASON, PaymentEventOperatorType.SYSTEM, null);
        }
        return orders.size();
    }

    @Transactional
    public RefundResult requestRefund(RefundCommand command) {
        PaymentOrder order = paymentOrderRepository.findById(command.orderId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "订单不存在"));
        if (order.isShopOrder()) {
            throw new BusinessException(ErrorCode.CONFLICT, "人工商城订单暂不支持在线退款");
        }
        if (order.getAiCreditAmount() != null && order.getAiCreditAmount() > 0) {
            throw new BusinessException(ErrorCode.CONFLICT, "算力点数订单暂不支持退款");
        }
        Long pendingAmount = paymentRefundRepository.sumAmountCentsByOrderIdAndStatus(
                order.getId(), RefundStatus.PENDING);
        int reservedAmount = pendingAmount == null ? 0 : pendingAmount.intValue();
        if (!order.canRefund(command.amountCents())) {
            throw new BusinessException(ErrorCode.CONFLICT, "当前订单状态或退款金额不允许退款");
        }
        if (order.getRefundedAmountCents() + reservedAmount + command.amountCents() > order.getAmountCents()) {
            throw new BusinessException(ErrorCode.CONFLICT, "存在待处理退款，剩余可退金额不足");
        }

        String refundNo = "LFR" + UUID.randomUUID().toString().replace("-", "");
        PaymentRefund refund = paymentRefundRepository.save(new PaymentRefund(
                order.getAppId(),
                order.getId(),
                refundNo,
                command.amountCents(),
                command.reason()
        ));
        paymentEventLogRepository.save(new PaymentEventLog(
                order.getAppId(), order.getId(), PaymentEventType.REFUND_CREATED, order.getPayChannel(),
                order.getPayProvider(), command.amountCents(), order.getTradeNo(),
                PaymentEventOperatorType.ADMIN, command.operatorId(),
                "{\"refundNo\":\"" + refund.getRefundNo() + "\"}"
        ));
        return new RefundResult(refund.getId(), refund.getRefundNo(), refund.getAmountCents(), refund.getStatus());
    }

    private void grantAiCredits(PaymentOrder order) {
        if (order.getAiCreditAmount() == null || order.getAiCreditAmount() <= 0) return;
        if (order.getUserId() == null) throw new BusinessException(ErrorCode.BAD_REQUEST, "算力点数订单必须绑定用户");
        if (order.isShopOrder() || order.getPointValidityUnit() != null) {
            int days = order.getPointValidityDays() == null ? 365 : order.getPointValidityDays();
            LocalDateTime expiresAt = order.getPointValidityUnit() == null
                    ? order.getPaidAt().plusDays(days)
                    : order.getPointValidityUnit().expiresAt(order.getPaidAt(), order.getPointValidityAmount());
            String wallet = order.getPointWalletId() == null
                    ? com.lianpayhub.repository.AiPointAccountRepository.ACCOUNT_WALLET : order.getPointWalletId();
            aiPointService.grantPurchasedPoints(order.getUserId(), order.getAppId(), wallet, order.getAiCreditAmount(),
                    order.getId(), expiresAt);
            return;
        }
        aiPointService.grant(order.getUserId(), order.getAppId(), order.getAiCreditAmount(),
                "payment-order:" + order.getId() + ":ai-credits", "AI_CREDITS_ORDER");
    }

    private boolean hasAiCredits(PaymentOrder order) {
        return order.getAiCreditAmount() != null && order.getAiCreditAmount() > 0;
    }

    private int membershipDuration(PaymentOrder order) {
        if (order.getMembershipDurationDays() != null) return order.getMembershipDurationDays();
        return packageInfoRepository.findById(order.getPackageId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "套餐不存在")).getDurationDays();
    }

    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<PaymentOrder> shopOrders(
            String appId, Long userId, Boolean pointsOrder, Boolean permanent, PayStatus status, int page, int size) {
        return paymentOrderRepository.findShopOrders(
                appId, userId, pointsOrder, permanent, status, org.springframework.data.domain.PageRequest.of(
                        Math.max(0, page), Math.min(100, Math.max(1, size))));
    }

    public PaymentOrder publicOrder(String orderNo) {
        return paymentOrderRepository.findByOrderNo(orderNo)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "订单不存在"));
    }

    public ChannelOrderResult queryChannelOrder(Long orderId) {
        Supplier<ChannelOrderResult> query = channelSnapshotRead.execute(status -> {
            PaymentOrder order = paymentOrderRepository.findById(orderId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "订单不存在"));
            return prepareChannelQuery(order);
        });
        return query.get();
    }

    private Supplier<ChannelOrderResult> prepareChannelQuery(PaymentOrder order) {
        PaymentProvider provider = providerRegistry.require(order.getPayChannel());
        PaymentChannelConfig config = paymentChannelConfigService.findByAppAndChannel(order.getAppId(), order.getPayChannel())
                .orElseThrow(() -> new BusinessException(ErrorCode.BAD_REQUEST, "支付渠道未配置"));
        PaymentChannelContext channel = new PaymentChannelContext(config);
        String orderNo = order.getOrderNo();
        String tradeNo = order.getTradeNo();
        return () -> provider.queryOrder(channel, orderNo, tradeNo);
    }

    public Map<String, Object> reconcileShopOrder(Long orderId, String operatorId) {
        return reconcileShopOrder(orderId, PaymentEventOperatorType.ADMIN, operatorId);
    }

    Map<String, Object> reconcileShopOrder(Long orderId, PaymentEventOperatorType operatorType, String operatorId) {
        PaymentOrder snapshot = paymentOrderRepository.findById(orderId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "订单不存在"));
        if (!isOnlineAlipayShopOrder(snapshot)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "只支持对支付宝商城订单补发权益");
        }
        if (snapshot.isPaid()) {
            return reconciliationResult(snapshot, false);
        }
        if (!canConfirmChannelPayment(snapshot)) {
            throw new BusinessException(ErrorCode.CONFLICT, "当前订单状态不允许补发权益");
        }
        ChannelOrderResult result = prepareChannelQuery(snapshot).get();
        if (!result.isSupported() || !result.isSuccess()
                || !("TRADE_SUCCESS".equals(result.getStatus()) || "TRADE_FINISHED".equals(result.getStatus()))) {
            throw new BusinessException(ErrorCode.CONFLICT, "支付宝尚未确认该订单支付成功");
        }
        return transactions.execute(status -> {
            PaymentOrder order = paymentOrderRepository.lockById(orderId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "订单不存在"));
            if (!isOnlineAlipayShopOrder(order) || !order.getOrderNo().equals(result.getOrderNo())
                    || !order.getAmountCents().equals(result.getAmountCents()) || !validTradeNo(result.getTradeNo())
                    || (order.getTradeNo() != null && !order.getTradeNo().equals(result.getTradeNo()))) {
                throw new BusinessException(ErrorCode.CONFLICT, "支付宝交易号、订单号或金额与本地订单不符");
            }
            if (order.isPaid()) {
                return reconciliationResult(order, false);
            }
            if (!canConfirmChannelPayment(order)) {
                throw new BusinessException(ErrorCode.CONFLICT, "当前订单状态不允许补发权益");
            }
            confirmChannelPayment(order, result.getTradeNo(), result.getTradeNo(), "{\"source\":\"channel-query\"}",
                    operatorType, operatorId);
            return reconciliationResult(order, true);
        });
    }

    private Map<String, Object> reconciliationResult(PaymentOrder order, boolean fulfilled) {
        Map<String, Object> result = new HashMap<>();
        result.put("orderNo", order.getOrderNo());
        result.put("tradeNo", order.getTradeNo());
        result.put("payStatus", order.getPayStatus());
        result.put("fulfilled", fulfilled);
        return result;
    }

    @Transactional
    public RefundResult refundToChannel(Long refundId, String operatorId) {
        PaymentRefund refund = paymentRefundRepository.findById(refundId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "退款单不存在"));
        PaymentOrder order = paymentOrderRepository.findById(refund.getOrderId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "订单不存在"));
        if (!refund.isPending()) {
            throw new BusinessException(ErrorCode.CONFLICT, "退款单已处理，不能重复退款");
        }
        PaymentProvider provider = providerRegistry.require(order.getPayChannel());
        PaymentChannelConfig config = paymentChannelConfigService.findByAppAndChannel(order.getAppId(), order.getPayChannel())
                .orElseThrow(() -> new BusinessException(ErrorCode.BAD_REQUEST, "支付渠道未配置"));
        ChannelRefundResult result = provider.refund(new PaymentChannelContext(config), order.getOrderNo(), order.getTradeNo(),
                refund.getRefundNo(), refund.getAmountCents(), refund.getReason());
        if (!result.isSupported()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, result.getMessage());
        }
        if (!result.isSuccess()) {
            refund.markFailed();
            paymentEventLogRepository.save(new PaymentEventLog(
                    order.getAppId(), order.getId(), PaymentEventType.REFUND_FAILED, order.getPayChannel(),
                    order.getPayProvider(), refund.getAmountCents(), order.getTradeNo(),
                    PaymentEventOperatorType.ADMIN, operatorId,
                    "{\"refundNo\":\"" + refund.getRefundNo() + "\",\"message\":\"" + escapeJson(result.getMessage()) + "\"}"
            ));
            return new RefundResult(refund.getId(), refund.getRefundNo(), refund.getAmountCents(), refund.getStatus());
        }
        return markRefundSuccess(refundId, result.getChannelRefundNo(), operatorId);
    }

    private void closeIfExpired(PaymentOrder order, String message) {
        if (order.isPending() && order.isExpired(LocalDateTime.now())) {
            closePendingOrder(order, PaymentOrder.EXPIRED_REASON, PaymentEventOperatorType.SYSTEM, null);
            throw new BusinessException(ErrorCode.CONFLICT, message);
        }
    }

    private boolean canConfirmChannelPayment(PaymentOrder order) {
        if (order.isPending()) {
            return isOnlineAlipayShopOrder(order) || !order.isExpired(LocalDateTime.now());
        }
        return isOnlineAlipayShopOrder(order) && order.getPayStatus() == PayStatus.CANCELLED
                && paymentEventLogRepository.findFirstByOrderIdAndEventTypeOrderByIdDesc(
                        order.getId(), PaymentEventType.ORDER_CLOSED)
                .map(event -> event.getOperatorType() == PaymentEventOperatorType.SYSTEM)
                .orElse(false);
    }

    private boolean isOnlineAlipayShopOrder(PaymentOrder order) {
        return order.isShopOrder() && !order.isManualShopOrder() && order.getPayChannel() == PayChannel.ALIPAY;
    }

    private boolean validTradeNo(String tradeNo) {
        return tradeNo != null && !tradeNo.trim().isEmpty() && tradeNo.length() <= 128;
    }

    private void confirmChannelPayment(PaymentOrder order, String tradeNo, String channelOrderNo, String evidence,
                                       PaymentEventOperatorType operatorType, String operatorId) {
        if (order.quotaProductId() != null && order.getUserId() != null) {
            memberService.lockUser(order.getUserId());
            LocalDateTime now = LocalDateTime.now();
            if (!order.isPending() || order.isExpired(now)) {
                products.findById(order.quotaProductId()).ifPresent(product -> checkPurchaseLimit(
                        product, productPlans.findById(order.quotaPlanId()).orElse(null), order.getUserId(), order.getId(), now));
            }
        }
        if (order.getPayStatus() == PayStatus.CANCELLED) {
            order.restoreAfterAutomaticClose();
        }
        order.markPaid(tradeNo, channelOrderNo, evidence);
        paymentEventLogRepository.save(new PaymentEventLog(
                order.getAppId(), order.getId(), PaymentEventType.PAYMENT_SUCCESS, order.getPayChannel(),
                order.getPayProvider(), order.getAmountCents(), tradeNo, operatorType, operatorId, evidence
        ));
        fulfill(order);
    }

    private void closePendingOrder(PaymentOrder order, String reason, PaymentEventOperatorType operatorType,
                                   String operatorId) {
        order.close(reason);
        paymentEventLogRepository.save(new PaymentEventLog(
                order.getAppId(), order.getId(), PaymentEventType.ORDER_CLOSED, order.getPayChannel(),
                order.getPayProvider(), order.getAmountCents(), order.getTradeNo(), operatorType, operatorId,
                "{\"reason\":\"" + escapeJson(reason) + "\"}"
        ));
    }

    private String safeCloseReason(String reason, String fallback) {
        if (reason == null || reason.trim().isEmpty()) {
            return fallback;
        }
        String value = reason.trim();
        return value.length() > 512 ? value.substring(0, 512) : value;
    }

    private int orderExpireMinutes() {
        Integer value = paymentProperties.getOrderExpireMinutes();
        return value == null || value < 1 ? 30 : value;
    }

    private String escapeJson(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    @Transactional
    public RefundResult markRefundSuccess(Long refundId, String channelRefundNo, String operatorId) {
        PaymentRefund refund = paymentRefundRepository.findById(refundId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "退款单不存在"));
        PaymentOrder order = paymentOrderRepository.findById(refund.getOrderId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "订单不存在"));
        if (!refund.isPending()) {
            throw new BusinessException(ErrorCode.CONFLICT, "退款单已处理，不能重复确认");
        }
        refund.markSuccess(channelRefundNo);
        order.markRefunded(refund.getAmountCents());
        memberService.handleRefund(order.getAppId(), order.getUserId(), order.getDeviceId(), order.getId());
        paymentEventLogRepository.save(new PaymentEventLog(
                order.getAppId(), order.getId(), PaymentEventType.REFUND_SUCCESS, order.getPayChannel(),
                order.getPayProvider(), refund.getAmountCents(), order.getTradeNo(),
                PaymentEventOperatorType.ADMIN, operatorId,
                "{\"refundNo\":\"" + refund.getRefundNo() + "\",\"channelRefundNo\":\"" + channelRefundNo + "\"}"
        ));
        return new RefundResult(refund.getId(), refund.getRefundNo(), refund.getAmountCents(), refund.getStatus());
    }

    @Transactional
    public RefundResult markRefundFailed(Long refundId, String operatorId) {
        PaymentRefund refund = paymentRefundRepository.findById(refundId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "退款单不存在"));
        PaymentOrder order = paymentOrderRepository.findById(refund.getOrderId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "订单不存在"));
        if (!refund.isPending()) {
            throw new BusinessException(ErrorCode.CONFLICT, "退款单已处理，不能重复确认");
        }
        refund.markFailed();
        paymentEventLogRepository.save(new PaymentEventLog(
                order.getAppId(), order.getId(), PaymentEventType.REFUND_FAILED, order.getPayChannel(),
                order.getPayProvider(), refund.getAmountCents(), order.getTradeNo(),
                PaymentEventOperatorType.ADMIN, operatorId,
                "{\"refundNo\":\"" + refund.getRefundNo() + "\"}"
        ));
        return new RefundResult(refund.getId(), refund.getRefundNo(), refund.getAmountCents(), refund.getStatus());
    }
}

package com.lianpayhub.domain.payment;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.BaseEntity;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "payment_order", indexes = {
        @Index(name = "idx_payment_order_no", columnList = "order_no", unique = true),
        @Index(name = "idx_payment_order_app", columnList = "app_id"),
        @Index(name = "idx_payment_order_user", columnList = "user_id"),
        @Index(name = "idx_payment_order_device", columnList = "device_id"),
        @Index(name = "uk_payment_order_shop_request", columnList = "app_id,user_id,shop_request_key", unique = true),
        @Index(name = "idx_payment_order_shop_quota", columnList = "app_id,user_id,shop_product_id,shop_plan_id"),
        @Index(name = "idx_payment_order_catalog_quota", columnList = "app_id,user_id,catalog_product_id,catalog_plan_id")
})
public class PaymentOrder extends BaseEntity {
    public static final String USER_CANCELLED_REASON = "用户取消订单";
    public static final String EXPIRED_REASON = "订单超时自动关闭";

    @Column(name = "last_reconcile_at", insertable = false, updatable = false)
    private LocalDateTime lastReconcileAt;


    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "app_id", nullable = false, length = 64)
    private String appId;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "device_id")
    private Long deviceId;

    @Column(name = "package_id", nullable = false)
    private Long packageId;

    @Column(name = "ai_credit_amount")
    private Integer aiCreditAmount;

    @Column(name = "membership_duration_days")
    private Integer membershipDurationDays;

    @Column(name = "point_validity_days")
    private Integer pointValidityDays;

    @Enumerated(EnumType.STRING)
    @Column(name = "point_validity_unit", length = 16)
    private com.lianpayhub.domain.product.PointValidityUnit pointValidityUnit;

    @Column(name = "point_validity_amount")
    private Integer pointValidityAmount;

    @Column(name = "point_wallet_id", length = 64)
    private String pointWalletId;

    public String getPointWalletId() { return pointWalletId; }

    public void setPointWalletId(String value) { pointWalletId = value; }

    @Column(name = "membership_scope", length = 64)
    private String membershipScope;

    @Column(name = "shop_plan_id")
    private Long shopPlanId;

    @Column(name = "shop_product_id")
    private Long shopProductId;

    @Column(name = "catalog_product_id")
    private Long catalogProductId;

    @Column(name = "catalog_plan_id")
    private Long catalogPlanId;

    public void recordCatalogPurchase(com.lianpayhub.domain.product.ProductPlan plan) {
        catalogProductId = plan.getProductId();
        catalogPlanId = plan.getId();
    }

    public Long quotaProductId() { return shopProductId == null ? catalogProductId : shopProductId; }
    public Long quotaPlanId() { return shopPlanId == null ? catalogPlanId : shopPlanId; }

    @Column(name = "permanent_membership", nullable = false, columnDefinition = "bit(1) default 0")
    private boolean permanentMembership;

    public boolean isPermanentMembership() { return permanentMembership; }
    public void setPermanentMembership(boolean value) { permanentMembership = value; }
    @Column(name = "shop_request_key", length = 64)
    private String shopRequestKey;
    @Enumerated(EnumType.STRING)
    @Column(name = "shop_pay_mode", length = 16)
    private PayMode shopPayMode;
    @com.fasterxml.jackson.annotation.JsonIgnore
    @Column(name = "shop_payment_params", columnDefinition = "LONGTEXT")
    private String shopPaymentParams;

    public void recordShopRequest(String key, PayMode mode) {
        shopRequestKey = key;
        shopPayMode = mode;
    }

    public PayMode getShopPayMode() { return shopPayMode; }

    @com.fasterxml.jackson.annotation.JsonIgnore
    public String getShopPaymentParams() { return shopPaymentParams; }

    public void recordShopPaymentParams(String value) { shopPaymentParams = value; }
    @Column(name = "shop_plan_name", length = 128)
    private String shopPlanName;
    @Column(name = "original_price_cents")
    private Integer originalPriceCents;
    @Column(name = "membership_type", length = 64)
    private String membershipType;
    @Column(name = "membership_level")
    private Integer membershipLevel;
    @Column(name = "duration_months")
    private Integer durationMonths;
    @Column(name = "combined_membership_duration", nullable = false)
    private boolean combinedMembershipDuration;

    public void snapshotPlan(com.lianpayhub.domain.product.ProductPlan plan,
                             com.lianpayhub.domain.product.ProductInfo product, boolean points) {
        shopPlanId = plan.getId();
        shopProductId = plan.getProductId();
        shopPlanName = plan.getPlanName();
        originalPriceCents = plan.getOriginalPriceCents();
        if (!points) {
            membershipType = product.getMembershipType();
            membershipLevel = product.getMembershipLevel();
            snapshotMembershipDuration(plan);
        }
    }

    public void snapshotMembershipDuration(com.lianpayhub.domain.product.ProductPlan plan) {
        durationMonths = plan.getDurationMonths();
        Integer days = plan.getDurationDays();
        membershipDurationDays = days != null && days > 0 ? days : null;
        combinedMembershipDuration = true;
    }
    public Long getShopPlanId() { return shopPlanId; }
    public String getShopPlanName() { return shopPlanName; }
    public Integer getOriginalPriceCents() { return originalPriceCents; }
    public String getMembershipType() { return membershipType; }
    public Integer getMembershipLevel() { return membershipLevel; }
    public Integer getDurationMonths() { return durationMonths; }

    @com.fasterxml.jackson.annotation.JsonIgnore
    public Integer getEffectiveMembershipDurationDays() {
        return durationMonths == null || combinedMembershipDuration ? membershipDurationDays : null;
    }

    public String getMembershipScope() { return membershipScope; }

    public void setMembershipScope(String value) { membershipScope = value; }

    public Integer getPointValidityDays() { return pointValidityDays; }

    public com.lianpayhub.domain.product.PointValidityUnit getPointValidityUnit() { return pointValidityUnit; }

    public Integer getPointValidityAmount() { return pointValidityAmount; }

    public void snapshotPointValidity(com.lianpayhub.domain.product.PointValidity validity) {
        pointValidityUnit = validity.unit;
        pointValidityAmount = validity.amount;
        pointValidityDays = validity.unit == com.lianpayhub.domain.product.PointValidityUnit.DAY ? validity.amount : null;
    }

    public Integer getMembershipDurationDays() { return membershipDurationDays; }

    public static PaymentOrder manual(String appId, Long userId, Long packageId, String orderNo,
                                      int amountCents, Integer points, Integer durationDays, LocalDateTime expireAt) {
        PaymentOrder order = new PaymentOrder(appId, userId, null, packageId, orderNo, amountCents,
                PayChannel.OTHER, "manual-shop", expireAt, points);
        order.membershipDurationDays = durationDays;
        return order;
    }

    public boolean isManualShopOrder() { return "manual-shop".equals(payProvider); }
    public boolean isShopOrder() { return shopPlanId != null || isManualShopOrder(); }

    public void useOnlineShopChannel(PayChannel channel, String provider, LocalDateTime expires) {
        payChannel = channel;
        payProvider = provider;
        expireAt = expires;
    }

    @Column(name = "order_no", nullable = false, length = 64, unique = true)
    private String orderNo;

    @Column(name = "amount_cents", nullable = false)
    private Integer amountCents;

    @Enumerated(EnumType.STRING)
    @Column(name = "pay_channel", nullable = false, length = 32)
    private PayChannel payChannel;

    @Column(name = "pay_provider", nullable = false, length = 64)
    private String payProvider;

    @Enumerated(EnumType.STRING)
    @Column(name = "pay_status", nullable = false, length = 32)
    private PayStatus payStatus = PayStatus.PENDING;

    @Column(name = "trade_no", length = 128)
    private String tradeNo;

    @Column(name = "channel_order_no", length = 128)
    private String channelOrderNo;

    @Lob
    @Column(name = "callback_data", columnDefinition = "LONGTEXT")
    private String callbackData;

    @Column(name = "callback_count", nullable = false)
    private Integer callbackCount = 0;

    @Column(name = "refunded_amount_cents", nullable = false)
    private Integer refundedAmountCents = 0;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    @Column(name = "manual_payment_reported_at")
    private LocalDateTime manualPaymentReportedAt;

    public LocalDateTime getManualPaymentReportedAt() { return manualPaymentReportedAt; }

    public void reportManualPayment(LocalDateTime now) {
        if (!isManualShopOrder() || payChannel != PayChannel.OTHER)
            throw new BusinessException(ErrorCode.BAD_REQUEST, "此订单不支持提交人工付款");
        if (!isPending() || isExpired(now))
            throw new BusinessException(ErrorCode.CONFLICT, "订单状态已变化或已过期，请刷新订单");
        this.manualPaymentReportedAt = now.withNano(0);
    }

    @Column(name = "expire_at")
    private LocalDateTime expireAt;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    @Column(name = "close_reason", length = 512)
    private String closeReason;

    protected PaymentOrder() {
    }

    public PaymentOrder(String appId, Long userId, Long deviceId, Long packageId, String orderNo,
                        Integer amountCents, PayChannel payChannel, String payProvider,
                        LocalDateTime expireAt) {
        this(appId, userId, deviceId, packageId, orderNo, amountCents, payChannel, payProvider, expireAt, null);
    }

    public PaymentOrder(String appId, Long userId, Long deviceId, Long packageId, String orderNo,
                        Integer amountCents, PayChannel payChannel, String payProvider,
                        LocalDateTime expireAt, Integer aiCreditAmount) {
        this.appId = appId;
        this.userId = userId;
        this.deviceId = deviceId;
        this.packageId = packageId;
        this.orderNo = orderNo;
        this.amountCents = amountCents;
        this.payChannel = payChannel;
        this.payProvider = payProvider;
        this.expireAt = expireAt;
        this.aiCreditAmount = aiCreditAmount;
    }

    public Long getId() {
        return id;
    }

    public String getAppId() {
        return appId;
    }

    public Long getUserId() {
        return userId;
    }

    public Long getDeviceId() {
        return deviceId;
    }

    public Long getPackageId() {
        return packageId;
    }

    public Integer getAiCreditAmount() { return aiCreditAmount; }

    public String getOrderNo() {
        return orderNo;
    }

    public Integer getAmountCents() {
        return amountCents;
    }

    public PayChannel getPayChannel() {
        return payChannel;
    }

    public String getPayProvider() {
        return payProvider;
    }

    public PayStatus getPayStatus() {
        return payStatus;
    }

    public String getTradeNo() {
        return tradeNo;
    }

    public String getChannelOrderNo() {
        return channelOrderNo;
    }

    public Integer getCallbackCount() {
        return callbackCount;
    }

    public Integer getRefundedAmountCents() {
        return refundedAmountCents;
    }

    public LocalDateTime getPaidAt() {
        return paidAt;
    }

    public LocalDateTime getExpireAt() {
        return expireAt;
    }

    public LocalDateTime getClosedAt() {
        return closedAt;
    }

    public String getCloseReason() {
        return closeReason;
    }

    public boolean isPaid() {
        return payStatus == PayStatus.PAID;
    }

    public boolean isPending() {
        return payStatus == PayStatus.PENDING;
    }

    public boolean isExpired(LocalDateTime now) {
        return manualPaymentReportedAt == null && expireAt != null && expireAt.isBefore(now);
    }

    public boolean canRefund(Integer amountCents) {
        return (payStatus == PayStatus.PAID || payStatus == PayStatus.PARTIAL_REFUNDED)
                && amountCents != null
                && amountCents > 0
                && refundedAmountCents + amountCents <= this.amountCents;
    }

    public void markRefunded(Integer amountCents) {
        if (!canRefund(amountCents)) {
            throw new BusinessException(ErrorCode.CONFLICT, "当前订单状态或退款金额不允许退款");
        }
        this.refundedAmountCents += amountCents;
        this.payStatus = this.refundedAmountCents.equals(this.amountCents)
                ? PayStatus.REFUNDED
                : PayStatus.PARTIAL_REFUNDED;
    }

    public void markPaid(String tradeNo, String channelOrderNo, String callbackData) {
        if (payStatus == PayStatus.PAID) {
            this.callbackCount++;
            return;
        }
        if (payStatus != PayStatus.PENDING) {
            throw new BusinessException(ErrorCode.CONFLICT, "当前订单状态不允许支付成功");
        }
        this.tradeNo = tradeNo;
        this.channelOrderNo = channelOrderNo;
        this.callbackData = callbackData;
        this.callbackCount++;
        this.payStatus = PayStatus.PAID;
        this.paidAt = LocalDateTime.now();
    }

    public void restoreAfterAutomaticClose() {
        if (!isShopOrder() || payChannel != PayChannel.ALIPAY || payStatus != PayStatus.CANCELLED) {
            throw new BusinessException(ErrorCode.CONFLICT, "当前订单不允许恢复");
        }
        this.payStatus = PayStatus.PENDING;
        this.closedAt = null;
        this.closeReason = null;
    }

    public void close(String reason) {
        if (payStatus != PayStatus.PENDING) {
            throw new BusinessException(ErrorCode.CONFLICT, "只有待支付订单可以关闭");
        }
        this.payStatus = PayStatus.CANCELLED;
        this.closedAt = LocalDateTime.now();
        this.closeReason = reason;
    }
}

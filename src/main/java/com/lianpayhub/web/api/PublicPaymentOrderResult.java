package com.lianpayhub.web.api;

import com.lianpayhub.domain.payment.PayChannel;
import com.lianpayhub.domain.payment.PayMode;
import com.lianpayhub.domain.payment.PayStatus;
import com.lianpayhub.domain.payment.PaymentOrder;
import java.time.LocalDateTime;

public class PublicPaymentOrderResult {
    private final com.lianpayhub.domain.product.PointValidityUnit pointValidityUnit;
    private final Integer pointValidityAmount;
    private final String orderNo;
    private final Integer amountCents;
    private final PayChannel payChannel;
    private final PayStatus payStatus;
    private final String closureStatus;
    private final String tradeNo;
    private final Integer points;
    private final Integer membershipDurationDays;
    private final Integer durationMonths;
    private final String shopPlanName;
    private final Long planId;
    private final LocalDateTime createdAt;
    private final LocalDateTime paidAt;
    private final LocalDateTime manualPaymentReportedAt;
    private final boolean manualShopOrder;
    private final LocalDateTime expireAt;
    private final PayMode payMode;
    private final boolean expired;
    private final boolean canResume;
    private final Integer refundedAmountCents;
    private final String membershipType;
    private final Integer membershipLevel;
    private final boolean permanentMembership;
    private final PurchasePointBatchResult pointBatch;

    public PublicPaymentOrderResult(PaymentOrder order) {
        this(order, null);
    }

    public PublicPaymentOrderResult(PaymentOrder order, PurchasePointBatchResult pointBatch) {
        this.pointBatch = pointBatch;
        this.orderNo = order.getOrderNo();
        this.amountCents = order.getAmountCents();
        this.payChannel = order.getPayChannel();
        this.payStatus = order.getPayStatus();
        this.closureStatus = order.getPayStatus() == PayStatus.CANCELLED ? closureStatus(order.getCloseReason()) : null;
        this.tradeNo = order.getTradeNo();
        this.points = order.getAiCreditAmount();
        this.pointValidityUnit = order.getPointValidityUnit() != null ? order.getPointValidityUnit() :
                order.getPointValidityDays() != null ? com.lianpayhub.domain.product.PointValidityUnit.DAY : null;
        this.pointValidityAmount = order.getPointValidityUnit() != null
                ? order.getPointValidityAmount() : order.getPointValidityDays();
        this.membershipDurationDays = order.getEffectiveMembershipDurationDays();
        this.durationMonths = order.getDurationMonths();
        this.shopPlanName = order.getShopPlanName();
        this.planId = order.getShopPlanId();
        this.refundedAmountCents = order.getRefundedAmountCents();
        this.membershipType = order.getMembershipType();
        this.membershipLevel = order.getMembershipLevel();
        this.permanentMembership = order.isPermanentMembership();
        this.createdAt = order.getCreatedAt();
        this.paidAt = order.getPaidAt();
        this.manualPaymentReportedAt = order.getManualPaymentReportedAt();
        this.manualShopOrder = order.isManualShopOrder();
        this.expireAt = order.getExpireAt();
        this.payMode = order.getShopPayMode();
        this.expired = order.isExpired(LocalDateTime.now());
        this.canResume = order.isPending() && !expired && order.getShopPaymentParams() != null;
    }

    public String getOrderNo() { return orderNo; }
    public Integer getAmountCents() { return amountCents; }
    public PayChannel getPayChannel() { return payChannel; }
    public PayStatus getPayStatus() { return payStatus; }
    public String getClosureStatus() { return closureStatus; }
    public String getTradeNo() { return tradeNo; }
    public Integer getPoints() { return points; }
    public com.lianpayhub.domain.product.PointValidityUnit getPointValidityUnit() { return pointValidityUnit; }
    public Integer getPointValidityAmount() { return pointValidityAmount; }
    public Integer getMembershipDurationDays() { return membershipDurationDays; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getPaidAt() { return paidAt; }
    public LocalDateTime getManualPaymentReportedAt() { return manualPaymentReportedAt; }
    public boolean isManualShopOrder() { return manualShopOrder; }
    public LocalDateTime getExpireAt() { return expireAt; }
    public Integer getDurationMonths() { return durationMonths; }
    public Long getPlanId() { return planId; }
    public String getShopPlanName() { return shopPlanName; }
    public PayMode getPayMode() { return payMode; }
    public boolean isExpired() { return expired; }
    public boolean isCanResume() { return canResume; }
    public Integer getRefundedAmountCents() { return refundedAmountCents; }
    public String getMembershipType() { return membershipType; }
    public Integer getMembershipLevel() { return membershipLevel; }
    public boolean isPermanentMembership() { return permanentMembership; }
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    public PurchasePointBatchResult getPointBatch() { return pointBatch; }

    private static String closureStatus(String reason) {
        if (PaymentOrder.EXPIRED_REASON.equals(reason)) return "EXPIRED";
        if (PaymentOrder.USER_CANCELLED_REASON.equals(reason)) return "CANCELLED";
        return "CLOSED";
    }
}

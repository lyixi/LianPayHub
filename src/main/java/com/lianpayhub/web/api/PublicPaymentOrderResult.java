package com.lianpayhub.web.api;

import com.lianpayhub.domain.payment.PayChannel;
import com.lianpayhub.domain.payment.PayStatus;
import com.lianpayhub.domain.payment.PaymentOrder;
import java.time.LocalDateTime;

public class PublicPaymentOrderResult {
    private final String orderNo;
    private final Integer amountCents;
    private final PayChannel payChannel;
    private final PayStatus payStatus;
    private final String tradeNo;
    private final Integer points;
    private final Integer membershipDurationDays;
    private final Integer durationMonths;
    private final String shopPlanName;
    private final LocalDateTime createdAt;
    private final LocalDateTime paidAt;
    private final LocalDateTime expireAt;

    public PublicPaymentOrderResult(PaymentOrder order) {
        this.orderNo = order.getOrderNo();
        this.amountCents = order.getAmountCents();
        this.payChannel = order.getPayChannel();
        this.payStatus = order.getPayStatus();
        this.tradeNo = order.getTradeNo();
        this.points = order.getAiCreditAmount();
        this.membershipDurationDays = order.getMembershipDurationDays();
        this.durationMonths = order.getDurationMonths();
        this.shopPlanName = order.getShopPlanName();
        this.createdAt = order.getCreatedAt();
        this.paidAt = order.getPaidAt();
        this.expireAt = order.getExpireAt();
    }

    public String getOrderNo() { return orderNo; }
    public Integer getAmountCents() { return amountCents; }
    public PayChannel getPayChannel() { return payChannel; }
    public PayStatus getPayStatus() { return payStatus; }
    public String getTradeNo() { return tradeNo; }
    public Integer getPoints() { return points; }
    public Integer getMembershipDurationDays() { return membershipDurationDays; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getPaidAt() { return paidAt; }
    public LocalDateTime getExpireAt() { return expireAt; }
}

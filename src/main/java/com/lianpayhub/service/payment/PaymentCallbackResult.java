package com.lianpayhub.service.payment;

public class PaymentCallbackResult {
    private final boolean verified;
    private final String orderNo;
    private final String tradeNo;
    private final String channelOrderNo;
    private final String rawPayload;
    private final Integer amountCents;

    public PaymentCallbackResult(boolean verified, String orderNo, String tradeNo,
                                 String channelOrderNo, String rawPayload) {
        this(verified, orderNo, tradeNo, channelOrderNo, rawPayload, null);
    }

    public PaymentCallbackResult(boolean verified, String orderNo, String tradeNo,
                                 String channelOrderNo, String rawPayload, Integer amountCents) {
        this.verified = verified;
        this.orderNo = orderNo;
        this.tradeNo = tradeNo;
        this.channelOrderNo = channelOrderNo;
        this.rawPayload = rawPayload;
        this.amountCents = amountCents;
    }

    public boolean verified() { return verified; }
    public String orderNo() { return orderNo; }
    public String tradeNo() { return tradeNo; }
    public String channelOrderNo() { return channelOrderNo; }
    public String rawPayload() { return rawPayload; }
    public Integer amountCents() { return amountCents; }
}

package com.lianpayhub.web.api;

import com.lianpayhub.domain.payment.PayMode;
import com.lianpayhub.domain.payment.PaymentOrder;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

public class ShopCheckoutResult {
    public final PublicPaymentOrderResult order;
    @Schema(implementation = PaymentParams.class)
    public final Map<String, Object> paymentParams;

    public ShopCheckoutResult(PaymentOrder order, Map<String, Object> paymentParams) {
        this.order = new PublicPaymentOrderResult(order);
        this.paymentParams = paymentParams;
    }

    public static class PaymentParams {
        public String orderNo;
        public Integer amountCents;
        public String subject;
        public String provider;
        public boolean configured;
        public PayMode payMode;
        @Schema(description = "支付宝 PAGE 或 WAP 支付链接")
        public String browserUrl;
        @Schema(description = "支付宝 APP SDK 订单字符串")
        public String orderString;
        @Schema(description = "支付宝 QR 支付二维码内容")
        public String qrCode;
        public String payUrl;
    }
}

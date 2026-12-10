package com.lianpayhub;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.domain.payment.PayChannel;
import com.lianpayhub.domain.payment.PayMode;
import com.lianpayhub.domain.payment.PaymentChannelConfig;
import com.lianpayhub.service.payment.PaymentCreateContext;
import com.lianpayhub.service.payment.provider.AlipayConfigFactory;
import com.lianpayhub.service.payment.provider.AlipayPaymentProvider;
import java.net.URI;
import java.net.URLDecoder;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class AlipayShopPaymentTest {
    @Test
    void signsMobileWebCheckoutWithTheOrderExpiry() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair keys = generator.generateKeyPair();
        String credentials = mapper.createObjectNode()
                .put("merchantPrivateKey", Base64.getEncoder().encodeToString(keys.getPrivate().getEncoded()))
                .put("alipayPublicKey", Base64.getEncoder().encodeToString(keys.getPublic().getEncoded()))
                .toString();
        String returnUrl = "https://example.test/account-purchase/index.html";
        PaymentChannelConfig config = new PaymentChannelConfig("shop", PayChannel.ALIPAY, "alipay", null,
                "2021000000000001", "https://example.test/api/payment/notify/alipay",
                mapper.createObjectNode().put("returnUrl", returnUrl).toString(), credentials);
        LocalDateTime expireAt = LocalDateTime.now().plusMinutes(30);
        AlipayPaymentProvider alipay = new AlipayPaymentProvider(new AlipayConfigFactory(mapper), mapper);
        Map<String, Object> params = alipay.createPayment(new PaymentCreateContext(
                "ORDER-WAP", 1250, "月度会员", PayMode.WAP, null, config, expireAt)).paymentParams();

        URI url = URI.create((String) params.get("browserUrl"));
        Map<String, String> query = new java.util.HashMap<>();
        for (String parameter : url.getRawQuery().split("&")) {
            String[] pair = parameter.split("=", 2);
            query.put(pair[0], URLDecoder.decode(pair[1], "UTF-8"));
        }
        JsonNode order = mapper.readTree(query.get("biz_content"));
        assertEquals("https", url.getScheme());
        assertEquals("alipay.trade.wap.pay", query.get("method"));
        assertEquals("QUICK_WAP_WAY", order.path("product_code").asText());
        assertEquals("12.5", order.path("total_amount").asText());
        assertEquals("ORDER-WAP", order.path("out_trade_no").asText());
        assertEquals(returnUrl, order.path("quit_url").asText());
        assertEquals(expireAt.atZone(ZoneId.systemDefault()).withZoneSameInstant(ZoneId.of("Asia/Shanghai"))
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")), order.path("time_expire").asText());
        assertNotNull(query.get("sign"));
    }
}

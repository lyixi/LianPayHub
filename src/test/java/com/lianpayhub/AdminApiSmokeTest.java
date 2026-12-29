package com.lianpayhub;

import com.lianpayhub.security.AdminAccess;
import com.lianpayhub.domain.admin.AdminPermissions;
import com.lianpayhub.domain.admin.AdminRole;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.repository.PaymentChannelConfigRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@MySqlIntegrationTest
@SpringBootTest(properties = {
        "spring.jpa.properties.hibernate.format_sql=false",
        "spring.jpa.show-sql=false",
        "spring.main.banner-mode=off",
        "spring.main.log-startup-info=false",
        "debug=false",
        "logging.level.root=WARN",
        "logging.level.org.springframework=WARN",
        "logging.level.org.hibernate=WARN",
        "logging.level.com.lianpayhub=INFO",
        "lianpayhub.security.jwt-secret=test-jwt-secret-for-smoke-test",
        "lianpayhub.admin.default-username=admin",
        "lianpayhub.admin.default-password=admin123456"
})
@AutoConfigureMockMvc
public class AdminApiSmokeTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    @org.springframework.beans.factory.annotation.Qualifier("requestMappingHandlerMapping")
    private org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping handlers;

    @Test
    void malformedInputReturnsBadRequestWithoutEchoingCredentials() throws Exception {
        mockMvc.perform(post("/admin/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"incomplete"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("请求参数不正确"));
    }

    @Test
    void everyAdminOperationMustHaveAReviewedPolicy() {
        handlers.getHandlerMethods().forEach((mapping, handler) -> {
            var policy = handler.getMethodAnnotation(AdminAccess.class);
            for (String path : mapping.getPatternValues()) {
                if (!path.startsWith("/admin/api/")) {
                    assertNull(policy, "管理接口不能挂载在其他路径 " + path);
                    continue;
                }
                assertNotNull(policy, "缺少权限声明 " + path);
                var methods = mapping.getMethodsCondition().getMethods();
                assertEquals(1, methods.size(), path);
                String operation = methods.iterator().next() + " " + path;
                var expected = switch (operation) {
                    case "POST /admin/api/auth/login" -> AdminAccess.Scope.LOGIN;
                    case "GET /admin/api/auth/me", "POST /admin/api/admin-users/me/change-password" ->
                            AdminAccess.Scope.SELF;
                    default -> path.startsWith("/admin/api/admin-users")
                            || path.startsWith("/admin/api/configuration-transfer/")
                            || path.equals("/admin/api/exports/admin-users")
                            || path.startsWith("/admin/api/demo/")
                            ? AdminAccess.Scope.SUPER_ADMIN : AdminAccess.Scope.PERMISSIONS;
                };
                assertEquals(expected, policy.scope(), operation);
                if (expected != AdminAccess.Scope.PERMISSIONS) {
                    assertEquals(0, policy.value().length, operation);
                    assertFalse(policy.fullWebsite(), operation);
                    continue;
                }
                var role = path.startsWith("/admin/api/website/") ? AdminRole.WEBSITE_ADMIN : AdminRole.BACKEND_ADMIN;
                var required = java.util.Set.of(policy.value());
                assertFalse(required.isEmpty(), operation);
                assertTrue(AdminPermissions.all(role).containsAll(required), operation + " " + required);
                assertEquals(operation.equals("POST /admin/api/website/automation-keys")
                        || operation.equals("PATCH /admin/api/website/automation-keys/{id}/status"),
                        policy.fullWebsite(), operation);
                for (String permission : required) {
                    assertEquals(operation.startsWith("GET "), permission.endsWith(".read"), operation);
                }
            }
        });
    }

    @Test
    void adminShellAndProtectedApiHaveSeparateRoutes() throws Exception {
        for (String tab : "dashboard content products posts pages media leads redirects automation settings".split(" ")) {
            for (String suffix : new String[]{"", "/"}) {
                mockMvc.perform(get("/admin/" + tab + suffix))
                        .andExpect(status().isOk())
                        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                                .forwardedUrl("/website-admin/index.html"));
            }
        }
        for (String path : new String[]{"/admin/api/products", "/admin/api/website/products", "/admin/api/auth/me",
                "/admin/api/unknown", "/admin/website/products", "/admin/auth/me", "/admin/unknown"}) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/admin/products")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/admin/auth/login")).andExpect(status().isUnauthorized());
    }

    @Test
    void businessControllersMustUseReviewedNamespaces() {
        handlers.getHandlerMethods().forEach((mapping, method) -> {
            String name = method.getBeanType().getName();
            if (!name.startsWith("com.lianpayhub.")) return;
            for (String path : mapping.getPatternValues()) {
                if (name.startsWith("com.lianpayhub.web.admin.") && !name.endsWith(".AdminUiController")) {
                    org.junit.jupiter.api.Assertions.assertTrue(path.startsWith("/admin/api/"),
                            "管理接口必须放在 /admin/api/ 下 " + path);
                }
                boolean known = path.startsWith("/admin/api/") || path.startsWith("/api/")
                        || path.startsWith("/public/") || path.startsWith("/v1/")
                        || path.startsWith("/files/private/") || path.equals("/mcp/website")
                        || path.equals("/p/{slug}")
                        || name.equals("com.lianpayhub.web.api.OfficialWebsitePageController")
                        || name.equals("com.lianpayhub.web.admin.AdminUiController")
                        || name.equals("com.lianpayhub.config.SwaggerUiRedirectController");
                org.junit.jupiter.api.Assertions.assertTrue(known, "未分类业务接口，请先配置授权规则 " + path);
            }
        });
    }

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PaymentChannelConfigRepository paymentConfigs;

    @Test
    public void alipayConfigurationWithLongCredentialsShouldSaveAndRedactAudit() throws Exception {
        MvcResult login = mockMvc.perform(post("/admin/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin123456\"}"))
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String authorization = "Bearer " + objectMapper.readTree(login.getResponse().getContentAsString())
                .path("data").path("token").asText();

        String syntheticKey = "synthetic-alipay-private-key-" + String.join("", Collections.nCopies(150, "abcd1234\n"));
        String credentials = objectMapper.createObjectNode()
                .put("merchantPrivateKey", syntheticKey)
                .put("alipayPublicKey", "synthetic-alipay-public-key").toString();
        String body = objectMapper.createObjectNode()
                .put("appId", "__PLATFORM__")
                .put("payChannel", "ALIPAY")
                .put("providerCode", "alipay")
                .put("credentialJson", credentials).toString();

        MvcResult created = mockMvc.perform(post("/admin/api/payment-configs")
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.credentialConfigured").value(true))
                .andExpect(jsonPath("$.data.credentialJson").doesNotExist())
                .andReturn();
        long id = objectMapper.readTree(created.getResponse().getContentAsString()).path("data").path("id").asLong();
        mockMvc.perform(get("/admin/api/payment-configs/" + id).header("Authorization", authorization))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(id))
                .andExpect(jsonPath("$.data.payChannel").value("ALIPAY"));

        MvcResult audit = mockMvc.perform(get("/admin/api/logs/admin-operations")
                        .header("Authorization", authorization))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.content[1].requestUri").value("/admin/api/payment-configs"))
                .andExpect(jsonPath("$.data.content[1].requestMethod").value("POST"))
                .andReturn();
        String auditResponse = audit.getResponse().getContentAsString();
        assertFalse(auditResponse.contains("synthetic-alipay"));
        JsonNode loggedBody = objectMapper.readTree(objectMapper.readTree(auditResponse)
                .path("data").path("content").get(1).path("requestBody").asText());
        assertEquals("******", loggedBody.path("credentialJson").asText());

        String credentialPatch = objectMapper.createObjectNode()
                .put("prodAlipayPublicKey", "synthetic-replacement-public-key")
                .put("merchantPrivateKey", "").toString();
        String updated = objectMapper.createObjectNode()
                .put("providerCode", "alipay")
                .put("merchantId", "updated-merchant")
                .put("mergeCredentials", true)
                .put("credentialJson", credentialPatch).toString();
        mockMvc.perform(put("/admin/api/payment-configs/" + id)
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updated))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(id))
                .andExpect(jsonPath("$.data.merchantId").value("updated-merchant"))
                .andExpect(jsonPath("$.data.credentialJson").doesNotExist());
        JsonNode savedCredentials = objectMapper.readTree(paymentConfigs.findById(id).get().getCredentialJson());
        assertEquals(syntheticKey, savedCredentials.path("merchantPrivateKey").asText());
        assertEquals("synthetic-replacement-public-key", savedCredentials.path("prodAlipayPublicKey").asText());
    }

    @Test
    public void adminPaymentFlowShouldBindAndSerializeJsonBody() throws Exception {
        mockMvc.perform(get("/console/"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/console/app.js"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin-ui/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/console/"));

        MvcResult loginResult = mockMvc.perform(post("/admin/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andReturn();

        JsonNode loginBody = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        org.junit.jupiter.api.Assertions.assertTrue(loginBody.path("data").path("defaultPasswordWarning").asBoolean());
        org.junit.jupiter.api.Assertions.assertFalse(loginBody.path("data").path("mustChangePassword").asBoolean());
        String token = loginBody.path("data").path("token").asText();
        Long currentAdminId = loginBody.path("data").path("adminId").asLong();

        MvcResult createdAdminResult = mockMvc.perform(post("/admin/api/admin-users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"operator\",\"password\":\"operator123\",\"displayName\":\"运营\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.username").value("operator"))
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andReturn();
        Long operatorId = objectMapper.readTree(createdAdminResult.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        mockMvc.perform(post("/admin/api/admin-users/" + operatorId + "/reset-password")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"newOperator123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/admin/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"operator\",\"password\":\"newOperator123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.defaultPasswordWarning").value(false))
                .andExpect(jsonPath("$.data.token").isNotEmpty());

        MvcResult operationLogResult = mockMvc.perform(get("/admin/api/logs/admin-operations")
                        .header("Authorization", "Bearer " + token)
                        .param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String operationLogBody = operationLogResult.getResponse().getContentAsString();
        assertFalse(operationLogBody.contains("operator123"));
        assertFalse(operationLogBody.contains("newOperator123"));

        mockMvc.perform(patch("/admin/api/admin-users/" + currentAdminId + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(409));

        mockMvc.perform(post("/admin/api/apps")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appId\":\"smoke-standard-app\",\"appName\":\"烟测标准 APP\",\"appType\":\"STANDARD\",\"needMobileLogin\":true,\"needDeviceVip\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        MvcResult appLoginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appId\":\"smoke-standard-app\",\"mobile\":\"13800000001\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.userId").isNumber())
                .andReturn();
        Long userId = objectMapper.readTree(appLoginResult.getResponse().getContentAsString())
                .path("data").path("userId").asLong();

        MvcResult bindingResult = mockMvc.perform(get("/admin/api/user-bindings")
                        .header("Authorization", "Bearer " + token)
                        .param("appId", "smoke-standard-app")
                        .param("userId", String.valueOf(userId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.content[0].appId").value("smoke-standard-app"))
                .andReturn();
        Long bindingId = objectMapper.readTree(bindingResult.getResponse().getContentAsString())
                .path("data").path("content").get(0).path("id").asLong();

        mockMvc.perform(patch("/admin/api/user-bindings/" + bindingId + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.status").value("DISABLED"));

        mockMvc.perform(patch("/admin/api/user-bindings/" + bindingId + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ENABLED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        MvcResult standardDeviceResult = mockMvc.perform(post("/api/device/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appId\":\"smoke-standard-app\",\"deviceCode\":\"standard-device-001\",\"deviceName\":\"标准设备\",\"deviceType\":\"ios\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").isNumber())
                .andReturn();
        Long standardDeviceId = objectMapper.readTree(standardDeviceResult.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        mockMvc.perform(post("/admin/api/devices/" + standardDeviceId + "/bind-user")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":" + userId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.userId").value(userId))
                .andExpect(jsonPath("$.data.bindStatus").value("BOUND"));

        mockMvc.perform(post("/admin/api/apps")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appId\":\"smoke-device-app\",\"appName\":\"烟测设备 APP\",\"appType\":\"DEVICE_ONLY\",\"needMobileLogin\":false,\"needDeviceVip\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.appId").value("smoke-device-app"))
                .andExpect(jsonPath("$.data.appSecret").isNotEmpty());

        MvcResult paymentConfigResult = mockMvc.perform(post("/admin/api/payment-configs")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appId\":\"smoke-device-app\",\"payChannel\":\"AGGREGATE\",\"providerCode\":\"mock-aggregate\",\"merchantId\":\"MCH-001\",\"channelAppId\":\"APP-001\",\"notifyUrl\":\"https://example.com/pay/notify\",\"configJson\":\"{\\\"mode\\\":\\\"test\\\"}\",\"credentialJson\":\"{\\\"privateKey\\\":\\\"secret-key\\\"}\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.providerCode").value("mock-aggregate"))
                .andExpect(jsonPath("$.data.credentialConfigured").value(true))
                .andExpect(jsonPath("$.data.credentialJson").doesNotExist())
                .andReturn();
        Long paymentConfigId = objectMapper.readTree(paymentConfigResult.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        MvcResult paymentConfigLogResult = mockMvc.perform(get("/admin/api/logs/admin-operations")
                        .header("Authorization", "Bearer " + token)
                        .param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        assertFalse(paymentConfigLogResult.getResponse().getContentAsString().contains("secret-key"));

        MvcResult packageResult = mockMvc.perform(post("/admin/api/packages")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appId\":\"smoke-device-app\",\"packageName\":\"月度会员\",\"packageType\":\"MEMBERSHIP\",\"priceCents\":990,\"durationDays\":30,\"benefitsText\":\"VIP\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").isNumber())
                .andReturn();
        Long packageId = objectMapper.readTree(packageResult.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        MvcResult deviceResult = mockMvc.perform(post("/api/device/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appId\":\"smoke-device-app\",\"deviceCode\":\"device-001\",\"deviceName\":\"测试设备\",\"deviceType\":\"android\",\"deviceFingerprint\":\"fingerprint-001\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").isNumber())
                .andReturn();
        Long deviceId = objectMapper.readTree(deviceResult.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        mockMvc.perform(patch("/admin/api/payment-configs/" + paymentConfigId + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/api/payment/create-order")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appId\":\"smoke-device-app\",\"deviceId\":" + deviceId
                                + ",\"packageId\":" + packageId + ",\"payChannel\":\"AGGREGATE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(409));

        mockMvc.perform(patch("/admin/api/payment-configs/" + paymentConfigId + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ENABLED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        MvcResult orderResult = mockMvc.perform(post("/api/payment/create-order")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appId\":\"smoke-device-app\",\"deviceId\":" + deviceId
                                + ",\"packageId\":" + packageId + ",\"payChannel\":\"AGGREGATE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.orderNo").isNotEmpty())
                .andExpect(jsonPath("$.data.paymentParams.provider").value("mock-aggregate"))
                .andExpect(jsonPath("$.data.paymentParams.configured").value(true))
                .andReturn();
        String orderNo = objectMapper.readTree(orderResult.getResponse().getContentAsString())
                .path("data").path("orderNo").asText();

        mockMvc.perform(post("/api/payment/notify/AGGREGATE")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"payload\":\"verified=true&orderNo=" + orderNo + "&tradeNo=SMOKE-001&status=SUCCESS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.processed").value(true));

        mockMvc.perform(get("/api/member/status")
                        .param("appId", "smoke-device-app")
                        .param("deviceId", String.valueOf(deviceId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.active").value(true));

        MvcResult orderListResult = mockMvc.perform(get("/admin/api/orders")
                        .header("Authorization", "Bearer " + token)
                        .param("appId", "smoke-device-app")
                        .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long orderId = objectMapper.readTree(orderListResult.getResponse().getContentAsString())
                .path("data").path("content").get(0).path("id").asLong();

        MvcResult refundResult = mockMvc.perform(post("/admin/api/refunds")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":" + orderId + ",\"amountCents\":100,\"reason\":\"smoke\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long refundId = objectMapper.readTree(refundResult.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        mockMvc.perform(post("/admin/api/refunds/" + refundId + "/mark-success")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channelRefundNo\":\"RF-SMOKE-001\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/admin/api/refunds/" + refundId + "/mark-success")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channelRefundNo\":\"RF-SMOKE-002\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(409));
    }
}

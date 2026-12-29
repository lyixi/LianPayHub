package com.lianpayhub.web.api;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.config.SecurityProperties;
import com.lianpayhub.domain.app.AppInfo;
import com.lianpayhub.domain.app.AppType;
import com.lianpayhub.domain.payment.PaymentOrder;
import com.lianpayhub.domain.product.*;
import com.lianpayhub.domain.purchase.PurchasePageConfig;
import com.lianpayhub.domain.purchase.PurchasePageStatus;
import com.lianpayhub.repository.ProductInfoRepository;
import com.lianpayhub.repository.ProductPlanRepository;
import com.lianpayhub.repository.PurchasePageConfigRepository;
import com.lianpayhub.service.app.AppService;
import com.lianpayhub.service.device.DeviceService;
import com.lianpayhub.service.payment.CreateOrderCommand;
import com.lianpayhub.service.payment.CreateOrderResult;
import com.lianpayhub.service.payment.PaymentService;
import com.lianpayhub.service.security.JwtService;
import com.lianpayhub.service.security.PurchaseSessionService;
import java.util.Collections;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class PurchaseReceiptTest {
    @Test
    void accountPurchaseUsesSessionOwnerAndOnlyAllowsReceiptForThatOrder() {
        PurchasePageConfigRepository pages = mock(PurchasePageConfigRepository.class);
        ProductInfoRepository products = mock(ProductInfoRepository.class);
        ProductPlanRepository plans = mock(ProductPlanRepository.class);
        AppService apps = mock(AppService.class);
        PaymentService payments = mock(PaymentService.class);
        PurchaseSessionService sessions = mock(PurchaseSessionService.class);
        SecurityProperties keys = new SecurityProperties();
        keys.setJwtSecret(java.util.Base64.getEncoder().encodeToString(new byte[32]));
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        PublicPurchasePageController controller = new PublicPurchasePageController(pages, products, plans,
                apps, payments, mock(DeviceService.class), sessions, new JwtService(keys), env);
        PurchasePageConfig page = mock(PurchasePageConfig.class);
        when(pages.findByPageSlug("shop")).thenReturn(Optional.of(page));
        when(page.getAppId()).thenReturn("app");
        when(page.getStatus()).thenReturn(PurchasePageStatus.PUBLISHED);
        AppInfo app = mock(AppInfo.class);
        when(apps.requireEnabledApp("app")).thenReturn(app);
        when(app.getAppType()).thenReturn(AppType.STANDARD);
        when(sessions.session("session")).thenReturn(new PurchaseSessionService.Session("app", 9L, 1L));
        CreatePublicPurchaseOrderRequest request = mock(CreatePublicPurchaseOrderRequest.class);
        when(request.pageSlug()).thenReturn("shop");
        when(request.userId()).thenReturn(10L);
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertThatThrownBy(() -> controller.createOrder(request, "session", response)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(payments);
        when(request.userId()).thenReturn(null);
        when(request.productId()).thenReturn(1L);
        when(request.planId()).thenReturn(2L);
        ProductInfo product = mock(ProductInfo.class);
        when(products.findById(1L)).thenReturn(Optional.of(product));
        when(product.getId()).thenReturn(1L);
        when(product.getAppId()).thenReturn("app");
        when(product.getProductType()).thenReturn(ProductType.VIP);
        when(product.getStatus()).thenReturn(ProductStatus.ENABLED);
        ProductPlan plan = mock(ProductPlan.class);
        when(plans.findById(2L)).thenReturn(Optional.of(plan));
        when(plan.getProductId()).thenReturn(1L);
        when(plan.getLegacyPackageId()).thenReturn(3L);
        when(plan.getStatus()).thenReturn(ProductPlanStatus.ENABLED);
        when(payments.createOrder(any(CreateOrderCommand.class), isNull(), eq(plan)))
                .thenReturn(new CreateOrderResult("A", 100, Collections.emptyMap()));
        controller.createOrder(request, "session", response);
        verify(payments).createOrder(argThat(command -> Long.valueOf(9L).equals(command.userId())), isNull(), eq(plan));
        String cookie = response.getHeader("Set-Cookie");
        assertThat(cookie).contains("HttpOnly", "Secure", "SameSite=Lax", "Path=/public/purchase-orders/A");
        String receipt = cookie.substring("order_receipt=".length(), cookie.indexOf(';'));
        PaymentOrder order = mock(PaymentOrder.class);
        when(order.getOrderNo()).thenReturn("A");
        when(payments.publicOrder("A")).thenReturn(order);
        assertThat(controller.status("A", receipt, response).getData().orderNo).isEqualTo("A");
        assertThatThrownBy(() -> controller.status("B", receipt, response)).isInstanceOf(BusinessException.class);
        verify(payments, never()).publicOrder("B");
    }
}

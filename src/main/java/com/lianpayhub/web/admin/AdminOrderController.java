package com.lianpayhub.web.admin;

import com.lianpayhub.security.AdminAccess;
import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.security.AdminPrincipal;
import com.lianpayhub.service.payment.ChannelOrderResult;
import com.lianpayhub.service.payment.PaymentService;
import com.lianpayhub.service.admin.AdminAggregateService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/api/orders")
public class AdminOrderController {

    private final PaymentService paymentService;
    private final AdminAggregateService adminAggregateService;

    public AdminOrderController(PaymentService paymentService, AdminAggregateService adminAggregateService) {
        this.paymentService = paymentService;
        this.adminAggregateService = adminAggregateService;
    }

    @AdminAccess("commerce.read")
    @GetMapping("/{id}/timeline")
    public ApiResponse<OrderTimelineResult> timeline(@PathVariable Long id) {
        return ApiResponse.ok(adminAggregateService.orderTimeline(id));
    }

    @AdminAccess("commerce.read")
    @GetMapping("/{id}/channel-query")
    public ApiResponse<ChannelOrderResult> channelQuery(@PathVariable Long id) {
        return ApiResponse.ok(paymentService.queryChannelOrder(id));
    }

    @AdminAccess("commerce.update")
    @PostMapping("/{id}/reconcile")
    public ApiResponse<Map<String, Object>> reconcile(@PathVariable Long id,
                                                       @AuthenticationPrincipal AdminPrincipal principal) {
        return ApiResponse.ok(paymentService.reconcileShopOrder(
                id, principal == null ? null : String.valueOf(principal.getAdminId())));
    }

    @AdminAccess("commerce.update")
    @PostMapping("/{id}/mark-paid")
    public ApiResponse<Void> markPaid(@PathVariable Long id,
                                      @Valid @RequestBody AdminMarkPaidRequest request,
                                      @AuthenticationPrincipal AdminPrincipal principal) {
        paymentService.markPaidByAdmin(
                id,
                request.tradeNo(),
                principal == null ? null : String.valueOf(principal.getAdminId())
        );
        return ApiResponse.ok();
    }

    @AdminAccess("commerce.update")
    @PostMapping("/{id}/close")
    public ApiResponse<Void> close(@PathVariable Long id,
                                   @RequestBody(required = false) AdminCloseOrderRequest request,
                                   @AuthenticationPrincipal AdminPrincipal principal) {
        paymentService.closeOrderByAdmin(
                id,
                request == null ? null : request.reason(),
                principal == null ? null : String.valueOf(principal.getAdminId())
        );
        return ApiResponse.ok();
    }
}

package com.lianpayhub.web.admin;

import com.lianpayhub.security.AdminAccess;
import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.domain.purchase.PurchaseLayoutType;
import com.lianpayhub.domain.purchase.PurchasePageConfig;
import com.lianpayhub.service.purchase.PurchasePageAdminService;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/api/purchase-pages")
public class AdminPurchasePageController {
    private final PurchasePageAdminService service;

    public AdminPurchasePageController(PurchasePageAdminService service) {
        this.service = service;
    }

    @AdminAccess("commerce.read")
    @GetMapping
    public ApiResponse<List<PurchasePageConfig>> list(@RequestParam String appId) {
        return ApiResponse.ok(service.list(appId));
    }

    @AdminAccess("commerce.read")
    @GetMapping("/{id}")
    public ApiResponse<PurchasePageConfig> detail(@PathVariable Long id) {
        return ApiResponse.ok(service.detail(id));
    }

    @AdminAccess("commerce.create")
    @PostMapping
    public ApiResponse<PurchasePageConfig> create(@Valid @RequestBody CreatePageRequest request) {
        return ApiResponse.ok(service.create(request.appId, request.pageSlug, request.title, request.subtitle,
                request.layoutType, request.themeJson, request.contentJson, request.defaultProductCode,
                request.defaultPlanCode, request.defaultPayChannel));
    }

    @AdminAccess("commerce.update")
    @PutMapping("/{id}")
    public ApiResponse<PurchasePageConfig> update(@PathVariable Long id, @Valid @RequestBody CreatePageRequest request) {
        return ApiResponse.ok(service.update(id, request.title, request.subtitle, request.layoutType,
                request.themeJson, request.contentJson, request.defaultProductCode, request.defaultPlanCode,
                request.defaultPayChannel));
    }

    @AdminAccess("commerce.update")
    @PatchMapping("/{id}/status")
    public ApiResponse<PurchasePageConfig> changeStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest request) {
        return ApiResponse.ok(service.changeStatus(id, request.status));
    }

    public static class StatusRequest {
        @NotNull public com.lianpayhub.domain.purchase.PurchasePageStatus status;
    }

    public static class CreatePageRequest {
        @NotBlank public String appId;
        @NotBlank public String pageSlug;
        @NotBlank public String title;
        public String subtitle;
        @NotNull public PurchaseLayoutType layoutType;
        public String themeJson;
        public String contentJson;
        public String defaultProductCode;
        public String defaultPlanCode;
        public com.lianpayhub.domain.payment.PayChannel defaultPayChannel;
    }
}

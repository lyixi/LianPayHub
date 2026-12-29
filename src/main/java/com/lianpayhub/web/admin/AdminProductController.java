package com.lianpayhub.web.admin;

import com.lianpayhub.security.AdminAccess;
import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.domain.product.*;
import com.lianpayhub.domain.ai.PointBenefits;
import com.lianpayhub.service.product.ProductAdminService;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/api/products")
public class AdminProductController {
    private final ProductAdminService service;

    public AdminProductController(ProductAdminService service) {
        this.service = service;
    }

    @AdminAccess("commerce.read")
    @GetMapping
    public ApiResponse<List<ProductAdminService.ProductListItem>> list(@RequestParam(required = false) String appId) {
        return ApiResponse.ok(service.list(appId));
    }

    @AdminAccess("commerce.read")
    @GetMapping("/{id}")
    public ApiResponse<ProductAdminService.ProductDetailResult> detail(@PathVariable Long id) {
        return ApiResponse.ok(service.detail(id));
    }

    @AdminAccess("commerce.create")
    @PostMapping
    public ApiResponse<ProductInfo> create(@Valid @RequestBody CreateProductRequest request) {
        return ApiResponse.ok(service.create(request.appId, request.productCode, request.productName,
                request.productType, request.subtypeId, request.description, request.benefitsText, request.sortOrder,
                request.pointBenefits, request.membershipLevel, request.displayGroup,
                request.pointValidityUnit, request.pointValidityAmount, request.purchaseLimit));
    }

    @AdminAccess("commerce.update")
    @PutMapping("/{id}")
    public ApiResponse<ProductInfo> update(@PathVariable Long id, @Valid @RequestBody UpdateProductRequest request) {
        return ApiResponse.ok(service.update(id, request.appId, request.productCode, request.productType,
                request.productName, request.description, request.benefitsText,
                request.sortOrder, request.subtypeId, request.pointBenefits, request.membershipLevel, request.displayGroup,
                request.pointValidityUnit, request.pointValidityAmount, request.purchaseLimit, request.purchaseLimitProvided()));
    }

    @AdminAccess("commerce.create")
    @PostMapping("/{id}/plans")
    public ApiResponse<ProductPlan> createPlan(@PathVariable Long id, @Valid @RequestBody CreatePlanRequest request) {
        return ApiResponse.ok(service.createPlan(id, request.planCode, request.planName, request.priceCents,
                request.originalPriceCents, request.durationDays, request.creditAmount, request.badgeText,
                request.benefitsText, request.sortOrder, request.legacyPackageId,
                request.membershipType, request.membershipLevel, request.durationMonths,
                request.autoPrice, request.autoOriginalPrice, request.pointValidityUnit, request.pointValidityAmount, request.purchaseLimit));
    }

    @AdminAccess("commerce.update")
    @PatchMapping("/{id}/status")
    public ApiResponse<ProductInfo> changeStatus(@PathVariable Long id, @RequestParam ProductStatus status) {
        return ApiResponse.ok(service.changeStatus(id, status));
    }

    @AdminAccess("commerce.update")
    @PatchMapping("/plans/{id}/status")
    public ApiResponse<ProductPlan> changePlanStatus(@PathVariable Long id, @RequestParam ProductPlanStatus status) {
        return ApiResponse.ok(service.changePlanStatus(id, status));
    }

    @AdminAccess("commerce.delete")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.deleteProduct(id);
        return ApiResponse.ok();
    }

    @AdminAccess("commerce.delete")
    @DeleteMapping("/plans/{id}")
    public ApiResponse<Void> deletePlan(@PathVariable Long id) {
        service.deletePlan(id);
        return ApiResponse.ok();
    }

    @AdminAccess("commerce.update")
    @PutMapping("/plans/{id}")
    public ApiResponse<ProductPlan> updatePlan(@PathVariable Long id, @Valid @RequestBody UpdatePlanRequest request) {
        return ApiResponse.ok(service.updatePlan(id, request.planCode, request.planName, request.priceCents, request.originalPriceCents,
                request.durationDays, request.creditAmount, request.badgeText, request.benefitsText, request.sortOrder,
                request.membershipType, request.membershipLevel, request.durationMonths,
                request.autoPrice, request.autoOriginalPrice, request.pointValidityUnit, request.pointValidityAmount,
                request.purchaseLimit, request.purchaseLimitProvided()));
    }

    public static class CreateProductRequest extends ProductDisplaySettings {
        @NotBlank public String appId;
        @jakarta.validation.constraints.Size(max = 64) public String productCode;
        @NotBlank @jakarta.validation.constraints.Size(max = 128) public String productName;
        @NotNull public ProductType productType;
        @jakarta.validation.constraints.Min(0) public Integer subtypeId;
        public String description;
        public String benefitsText;
        public Integer sortOrder;
        @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(100) public Integer membershipLevel;
        @Valid public PointBenefits pointBenefits;
    }

    public static class CreatePlanRequest extends MembershipTerms {
        @NotBlank public String planCode;
        @NotBlank public String planName;
        @NotNull public Integer priceCents;
        public Integer originalPriceCents;
        @jakarta.validation.constraints.Min(0) public Integer durationDays;
        public Integer creditAmount;
        public String badgeText;
        public String benefitsText;
        public Integer sortOrder;
        public Long legacyPackageId;
    }

    public static class UpdateProductRequest extends ProductDisplaySettings {
        @jakarta.validation.constraints.Pattern(regexp = "\\S{1,64}") public String appId;
        @jakarta.validation.constraints.Size(max = 64) public String productCode;
        public ProductType productType;
        @NotBlank @jakarta.validation.constraints.Size(max = 128) public String productName;
        @jakarta.validation.constraints.Min(0) public Integer subtypeId;
        public String description;
        public String benefitsText;
        public Integer sortOrder;
        @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(100) public Integer membershipLevel;
        @Valid public PointBenefits pointBenefits;
    }

    public static class UpdatePlanRequest extends MembershipTerms {
        @jakarta.validation.constraints.Size(max = 64) public String planCode;
        @NotBlank public String planName;
        @NotNull public Integer priceCents;
        public Integer originalPriceCents;
        @jakarta.validation.constraints.Min(0) public Integer durationDays;
        public Integer creditAmount;
        public String badgeText;
        public String benefitsText;
        public Integer sortOrder;
    }

    public static class ProductDisplaySettings extends PointValiditySettings {
        @jakarta.validation.constraints.Size(max = 64) public String displayGroup;
    }

    public static class PointValiditySettings {
        public PointValidityUnit pointValidityUnit;
        @jakarta.validation.constraints.Min(1) public Integer pointValidityAmount;
        @jakarta.validation.constraints.Min(1) public Integer purchaseLimit;
        private boolean purchaseLimitProvided;

        @com.fasterxml.jackson.annotation.JsonSetter("purchaseLimit")
        public void setPurchaseLimit(Integer limit) {
            purchaseLimit = limit;
            purchaseLimitProvided = true;
        }

        boolean purchaseLimitProvided() { return purchaseLimitProvided; }
    }

    public static class MembershipTerms extends PointValiditySettings {
        public Boolean autoPrice;
        public Boolean autoOriginalPrice;
        @Deprecated
        @jakarta.validation.constraints.Pattern(regexp = "[a-zA-Z0-9_-]{1,64}") public String membershipType;
        @Deprecated
        @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(100) public Integer membershipLevel;
        @jakarta.validation.constraints.Min(0) @jakarta.validation.constraints.Max(120) public Integer durationMonths;
    }
}

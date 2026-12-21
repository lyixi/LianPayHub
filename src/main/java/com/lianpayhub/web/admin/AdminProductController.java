package com.lianpayhub.web.admin;

import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.domain.product.*;
import com.lianpayhub.domain.ai.PointBenefits;
import com.lianpayhub.service.product.ProductAdminService;
import java.util.List;
import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/products")
public class AdminProductController {
    private final ProductAdminService service;

    public AdminProductController(ProductAdminService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<List<ProductInfo>> list(@RequestParam String appId) {
        return ApiResponse.ok(service.list(appId));
    }

    @GetMapping("/{id}")
    public ApiResponse<ProductAdminService.ProductDetailResult> detail(@PathVariable Long id) {
        return ApiResponse.ok(service.detail(id));
    }

    @PostMapping
    public ApiResponse<ProductInfo> create(@Valid @RequestBody CreateProductRequest request) {
        return ApiResponse.ok(service.create(request.appId, request.productCode, request.productName,
                request.productType, request.subtypeId, request.description, request.benefitsText, request.sortOrder,
                request.pointBenefits, request.membershipLevel));
    }

    @PutMapping("/{id}")
    public ApiResponse<ProductInfo> update(@PathVariable Long id, @Valid @RequestBody UpdateProductRequest request) {
        return ApiResponse.ok(service.update(id, request.productName, request.description, request.benefitsText,
                request.sortOrder, request.subtypeId, request.pointBenefits, request.membershipLevel));
    }

    @PostMapping("/{id}/plans")
    public ApiResponse<ProductPlan> createPlan(@PathVariable Long id, @Valid @RequestBody CreatePlanRequest request) {
        return ApiResponse.ok(service.createPlan(id, request.planCode, request.planName, request.priceCents,
                request.originalPriceCents, request.durationDays, request.creditAmount, request.badgeText,
                request.benefitsText, request.sortOrder, request.legacyPackageId,
                request.membershipType, request.membershipLevel, request.durationMonths,
                request.autoPrice, request.autoOriginalPrice));
    }

    @PatchMapping("/{id}/status")
    public ApiResponse<ProductInfo> changeStatus(@PathVariable Long id, @RequestParam ProductStatus status) {
        return ApiResponse.ok(service.changeStatus(id, status));
    }

    @PatchMapping("/plans/{id}/status")
    public ApiResponse<ProductPlan> changePlanStatus(@PathVariable Long id, @RequestParam ProductPlanStatus status) {
        return ApiResponse.ok(service.changePlanStatus(id, status));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.deleteProduct(id);
        return ApiResponse.ok();
    }

    @DeleteMapping("/plans/{id}")
    public ApiResponse<Void> deletePlan(@PathVariable Long id) {
        service.deletePlan(id);
        return ApiResponse.ok();
    }

    @PutMapping("/plans/{id}")
    public ApiResponse<ProductPlan> updatePlan(@PathVariable Long id, @Valid @RequestBody UpdatePlanRequest request) {
        return ApiResponse.ok(service.updatePlan(id, request.planName, request.priceCents, request.originalPriceCents,
                request.durationDays, request.creditAmount, request.badgeText, request.benefitsText, request.sortOrder,
                request.membershipType, request.membershipLevel, request.durationMonths,
                request.autoPrice, request.autoOriginalPrice));
    }

    public static class CreateProductRequest {
        @NotBlank public String appId;
        @javax.validation.constraints.Size(max = 64) public String productCode;
        @NotBlank @javax.validation.constraints.Size(max = 128) public String productName;
        @NotNull public ProductType productType;
        @javax.validation.constraints.Min(0) public Integer subtypeId;
        public String description;
        public String benefitsText;
        public Integer sortOrder;
        @javax.validation.constraints.Min(1) @javax.validation.constraints.Max(100) public Integer membershipLevel;
        @Valid public PointBenefits pointBenefits;
    }

    public static class CreatePlanRequest extends MembershipTerms {
        @NotBlank public String planCode;
        @NotBlank public String planName;
        @NotNull public Integer priceCents;
        public Integer originalPriceCents;
        @javax.validation.constraints.Min(0) public Integer durationDays;
        public Integer creditAmount;
        public String badgeText;
        public String benefitsText;
        public Integer sortOrder;
        public Long legacyPackageId;
    }

    public static class UpdateProductRequest {
        @NotBlank @javax.validation.constraints.Size(max = 128) public String productName;
        @javax.validation.constraints.Min(0) public Integer subtypeId;
        public String description;
        public String benefitsText;
        public Integer sortOrder;
        @javax.validation.constraints.Min(1) @javax.validation.constraints.Max(100) public Integer membershipLevel;
        @Valid public PointBenefits pointBenefits;
    }

    public static class UpdatePlanRequest extends MembershipTerms {
        @NotBlank public String planName;
        @NotNull public Integer priceCents;
        public Integer originalPriceCents;
        @javax.validation.constraints.Min(0) public Integer durationDays;
        public Integer creditAmount;
        public String badgeText;
        public String benefitsText;
        public Integer sortOrder;
    }

    public static class MembershipTerms {
        public Boolean autoPrice;
        public Boolean autoOriginalPrice;
        @Deprecated
        @javax.validation.constraints.Pattern(regexp = "[a-zA-Z0-9_-]{1,64}") public String membershipType;
        @Deprecated
        @javax.validation.constraints.Min(1) @javax.validation.constraints.Max(100) public Integer membershipLevel;
        @javax.validation.constraints.Min(0) @javax.validation.constraints.Max(120) public Integer durationMonths;
    }
}

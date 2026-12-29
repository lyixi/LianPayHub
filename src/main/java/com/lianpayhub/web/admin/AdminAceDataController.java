package com.lianpayhub.web.admin;

import com.lianpayhub.security.AdminAccess;
import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.service.ai.AceDataService;
import com.lianpayhub.service.ai.AcePricingCatalogService;
import com.lianpayhub.service.ai.AiProviderAdminService;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/api/ai-platforms")
public class AdminAceDataController {
    private final AceDataService ace;
    private final AiProviderAdminService platforms;
    private final AcePricingCatalogService pricing;
    public AdminAceDataController(AceDataService ace, AiProviderAdminService platforms, AcePricingCatalogService pricing) {
        this.ace = ace; this.platforms = platforms; this.pricing = pricing;
    }
    @AdminAccess("channels.read")
    @GetMapping("/acedata/operations")
    public ApiResponse<List<Map<String, Object>>> operations() { return ApiResponse.ok(ace.operations()); }
    @AdminAccess("channels.read")
    @GetMapping("/acedata/prices")
    public ApiResponse<Map<String, Object>> prices() { return ApiResponse.ok(pricing.catalog()); }
    @AdminAccess("channels.update")
    @PostMapping("/acedata/prices/refresh")
    public ApiResponse<Map<String, Object>> refreshPrices() { return ApiResponse.ok(pricing.refresh()); }
    @AdminAccess("channels.update")
    @PostMapping("/{id}/acedata/invoke")
    public ApiResponse<Object> invoke(@PathVariable Long id, @Valid @RequestBody InvokeRequest request) {
        return ApiResponse.ok(ace.invoke(platforms.detail(id), request.operation, request.parameters, null));
    }
    public static class InvokeRequest {
        @NotBlank public String operation;
        public Map<String, Object> parameters;
    }
}

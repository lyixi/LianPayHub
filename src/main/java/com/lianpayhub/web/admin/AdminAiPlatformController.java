package com.lianpayhub.web.admin;

import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.service.ai.AiProviderAdminService;
import java.util.List;
import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/ai-platforms")
public class AdminAiPlatformController {
    private final AiProviderAdminService service;
    private final com.lianpayhub.service.ai.AiModelCatalogService models;
    private final com.lianpayhub.service.ai.ProviderModelCatalogService catalogs;

    public AdminAiPlatformController(AiProviderAdminService service, com.lianpayhub.service.ai.ProviderModelCatalogService catalogs,
                                     com.lianpayhub.service.ai.AiModelCatalogService models) {
        this.service = service;
        this.catalogs = catalogs;
        this.models = models;
    }

    @GetMapping
    public ApiResponse<List<AiProviderConfig>> list() { return ApiResponse.ok(service.list()); }

    @io.swagger.v3.oas.annotations.Operation(summary = "已有同类平台的模型与价格，用于新建平台选择模型")
    @GetMapping("/models")
    public ApiResponse<List<java.util.Map<String, Object>>> providerModels(@RequestParam String providerCode,
            @RequestParam(required = false) String type) {
        return ApiResponse.ok(models.providerModels(providerCode, type));
    }

    @io.swagger.v3.oas.annotations.Operation(summary = "平台模型与价格；独立于 APP 绑定，包含计量单位、原币单价和点数价格")
    @GetMapping("/{id}/models")
    public ApiResponse<List<java.util.Map<String, Object>>> models(@PathVariable Long id,
            @RequestParam(required = false) String type) {
        return ApiResponse.ok(models.platformModels(id, type));
    }

    @GetMapping("/{id}")
    public ApiResponse<AiProviderConfig> detail(@PathVariable Long id) { return ApiResponse.ok(service.detail(id)); }

    @PostMapping
    public ApiResponse<AiProviderConfig> create(@Valid @RequestBody UpsertAiPlatformRequest request) {
        return ApiResponse.ok(service.create(request.providerCode, request.displayName, request.baseUrl, request.consoleBaseUrl, request.configJson, request.credentialJson));
    }

    @PutMapping("/{id}")
    public ApiResponse<AiProviderConfig> update(@PathVariable Long id, @Valid @RequestBody UpsertAiPlatformRequest request) {
        return ApiResponse.ok(service.update(id, request.displayName, request.baseUrl, request.consoleBaseUrl, request.configJson, request.credentialJson));
    }

    @PatchMapping("/{id}/status")
    public ApiResponse<AiProviderConfig> status(@PathVariable Long id, @RequestBody StatusRequest request) {
        return ApiResponse.ok(service.changeStatus(id, request.enabled));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ApiResponse.ok(null);
    }

    @GetMapping("/{id}/model-catalog")
    public ApiResponse<java.util.Map<String, Object>> modelCatalog(@PathVariable Long id) {
        return ApiResponse.ok(catalogs.status(id));
    }

    @PostMapping("/{id}/model-catalog/refresh")
    public ApiResponse<java.util.Map<String, Object>> refreshModelCatalog(@PathVariable Long id) {
        return ApiResponse.ok(catalogs.refresh(id));
    }

    @GetMapping("/{id}/moacode/pricing")
    public ApiResponse<java.util.Map<String, Object>> moacodePricing(@PathVariable Long id) {
        return ApiResponse.ok(catalogs.status(id));
    }

    @GetMapping("/{id}/moacode/usage")
    public ApiResponse<java.util.Map<String, Object>> moacodeUsage(@PathVariable Long id) {
        return ApiResponse.ok(service.moacodeUsage(id));
    }

    @GetMapping("/{id}/account-balance")
    public ApiResponse<java.util.Map<String, Object>> accountBalance(@PathVariable Long id) {
        return ApiResponse.ok(service.accountBalance(id));
    }

    public static class UpsertAiPlatformRequest {
        @NotBlank public String providerCode;
        @NotBlank public String displayName;
        public String baseUrl;
        public String consoleBaseUrl;
        public String configJson;
        public String credentialJson;
    }
    public static class StatusRequest { public boolean enabled; }
}

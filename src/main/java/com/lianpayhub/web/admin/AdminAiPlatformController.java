package com.lianpayhub.web.admin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.service.ai.AiProviderAdminService;
import com.lianpayhub.service.ai.AceDataBalanceService;
import java.util.List;
import java.util.stream.Collectors;
import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/ai-platforms")
public class AdminAiPlatformController {
    private final AiProviderAdminService service;
    private final ObjectMapper objectMapper;
    private final com.lianpayhub.service.ai.AiModelCatalogService models;
    private final com.lianpayhub.service.ai.ProviderModelCatalogService catalogs;

    public AdminAiPlatformController(AiProviderAdminService service, com.lianpayhub.service.ai.ProviderModelCatalogService catalogs,
                                     com.lianpayhub.service.ai.AiModelCatalogService models, ObjectMapper objectMapper) {
        this.service = service;
        this.catalogs = catalogs;
        this.models = models;
        this.objectMapper = objectMapper;
    }

    @GetMapping
    public ApiResponse<List<ObjectNode>> list() {
        return ApiResponse.ok(service.list().stream().map(this::platformView).collect(Collectors.toList()));
    }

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
    public ApiResponse<ObjectNode> detail(@PathVariable Long id) { return ApiResponse.ok(platformView(service.detail(id))); }

    @PostMapping
    public ApiResponse<ObjectNode> create(@Valid @RequestBody UpsertAiPlatformRequest request) {
        return ApiResponse.ok(platformView(service.create(request.providerCode, request.displayName, request.baseUrl, request.consoleBaseUrl, request.configJson, request.credentialJson)));
    }

    @PutMapping("/{id}")
    public ApiResponse<ObjectNode> update(@PathVariable Long id, @Valid @RequestBody UpsertAiPlatformRequest request) {
        return ApiResponse.ok(platformView(service.update(id, request.displayName, request.baseUrl, request.consoleBaseUrl, request.configJson, request.credentialJson)));
    }

    @PatchMapping("/{id}/status")
    public ApiResponse<ObjectNode> status(@PathVariable Long id, @RequestBody StatusRequest request) {
        return ApiResponse.ok(platformView(service.changeStatus(id, request.enabled)));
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

    private ObjectNode platformView(AiProviderConfig config) {
        ObjectNode result = objectMapper.valueToTree(config);
        if ("acedata".equals(config.getProviderCode())) {
            boolean configured = false;
            result.remove("credentialJson");
            try {
                String json = config.getCredentialJson();
                JsonNode credential = objectMapper.readTree(json == null ? "{}" : json);
                configured = credential != null && !credential.path(AceDataBalanceService.PLATFORM_TOKEN).asText("").trim().isEmpty();
            } catch (java.io.IOException ignored) {
                // A malformed credential can be replaced in the configuration form.
            }
            result.put("balanceTokenConfigured", configured);
        }
        return result;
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

package com.lianpayhub.web.admin;

import com.lianpayhub.security.AdminAccess;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.service.ai.AiProviderAdminService;
import com.lianpayhub.service.ai.AceDataBalanceService;
import java.util.List;
import java.util.stream.Collectors;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/api/ai-platforms")
public class AdminAiPlatformController {
    private static final String MASK = "********";
    private static final int MIN_LENGTH_FOR_PREVIEW = 24;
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

    @AdminAccess("channels.read")
    @GetMapping
    public ApiResponse<List<ObjectNode>> list() {
        return ApiResponse.ok(service.list().stream().map(this::platformView).collect(Collectors.toList()));
    }

    @io.swagger.v3.oas.annotations.Operation(summary = "已有同类平台的模型与价格，用于新建平台选择模型")
    @AdminAccess("channels.read")
    @GetMapping("/models")
    public ApiResponse<List<java.util.Map<String, Object>>> providerModels(@RequestParam String providerCode,
            @RequestParam(required = false) String type) {
        return ApiResponse.ok(models.providerModels(providerCode, type));
    }

    @io.swagger.v3.oas.annotations.Operation(summary = "平台模型与价格；独立于 APP 绑定，包含计量单位、原币单价和点数价格")
    @AdminAccess("channels.read")
    @GetMapping("/{id}/models")
    public ApiResponse<List<java.util.Map<String, Object>>> models(@PathVariable Long id,
            @RequestParam(required = false) String type) {
        return ApiResponse.ok(models.platformModels(id, type));
    }

    @AdminAccess("channels.read")
    @GetMapping("/{id}")
    public ApiResponse<ObjectNode> detail(@PathVariable Long id) { return ApiResponse.ok(platformView(service.detail(id))); }

    @AdminAccess("channels.create")
    @PostMapping
    public ApiResponse<ObjectNode> create(@Valid @RequestBody UpsertAiPlatformRequest request) {
        return ApiResponse.ok(platformView(service.create(request.providerCode, request.displayName, request.baseUrl, request.consoleBaseUrl, request.configJson, request.credentialJson)));
    }

    @AdminAccess("channels.update")
    @PutMapping("/{id}")
    public ApiResponse<ObjectNode> update(@PathVariable Long id, @Valid @RequestBody UpsertAiPlatformRequest request) {
        return ApiResponse.ok(platformView(service.update(id, request.displayName, request.baseUrl,
                request.consoleBaseUrl, request.configJson, request.credentialJson, request.mergeCredentials)));
    }

    @AdminAccess("channels.update")
    @PatchMapping("/{id}/status")
    public ApiResponse<ObjectNode> status(@PathVariable Long id, @RequestBody StatusRequest request) {
        return ApiResponse.ok(platformView(service.changeStatus(id, request.enabled)));
    }

    @AdminAccess("channels.delete")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ApiResponse.ok(null);
    }

    @AdminAccess("channels.read")
    @GetMapping("/{id}/model-catalog")
    public ApiResponse<java.util.Map<String, Object>> modelCatalog(@PathVariable Long id) {
        return ApiResponse.ok(catalogs.status(id));
    }

    @AdminAccess("channels.update")
    @PostMapping("/{id}/model-catalog/refresh")
    public ApiResponse<java.util.Map<String, Object>> refreshModelCatalog(@PathVariable Long id) {
        return ApiResponse.ok(catalogs.refresh(id));
    }

    @AdminAccess("channels.read")
    @GetMapping("/{id}/moacode/pricing")
    public ApiResponse<java.util.Map<String, Object>> moacodePricing(@PathVariable Long id) {
        return ApiResponse.ok(catalogs.status(id));
    }

    @AdminAccess("channels.read")
    @GetMapping("/{id}/moacode/usage")
    public ApiResponse<java.util.Map<String, Object>> moacodeUsage(@PathVariable Long id) {
        return ApiResponse.ok(service.moacodeUsage(id));
    }

    @AdminAccess("channels.read")
    @GetMapping("/{id}/account-balance")
    public ApiResponse<java.util.Map<String, Object>> accountBalance(@PathVariable Long id) {
        return ApiResponse.ok(service.accountBalance(id));
    }

    private ObjectNode platformView(AiProviderConfig config) {
        ObjectNode result = objectMapper.valueToTree(config);
        JsonNode credential = objectMapper.missingNode();
        try {
            if (config.getCredentialJson() != null) {
                JsonNode stored = objectMapper.readTree(config.getCredentialJson());
                if (stored != null && stored.isObject()) credential = stored;
            }
        } catch (java.io.IOException ignored) {
            // Keep the form available so an administrator can replace an invalid credential.
        }
        String key = firstCredential(credential, "modelApiKey", "apiKey", "adminApiKey");
        result.put("apiKeyPreview", key == null ? null : apiKeyPreview(key));
        if ("acedata".equals(config.getProviderCode())) {
            result.put("balanceTokenConfigured", firstCredential(credential, AceDataBalanceService.PLATFORM_TOKEN) != null);
        }
        if ("moacode".equals(config.getProviderCode())) {
            result.put("usageCookieConfigured", firstCredential(credential, "usageCookie", "forwardKey", "cookie") != null);
        }
        return result;
    }

    private String firstCredential(JsonNode credential, String... names) {
        for (String name : names) {
            JsonNode field = credential.path(name);
            if (field.isTextual() && !field.asText().trim().isEmpty()) return field.asText().trim();
        }
        return null;
    }

    private String apiKeyPreview(String key) {
        if (key.length() < MIN_LENGTH_FOR_PREVIEW || key.startsWith("-----")
                || !key.chars().allMatch(character -> character >= 33 && character <= 126)) {
            return MASK;
        }
        return key.substring(0, 4) + MASK + key.substring(key.length() - 4);
    }

    public static class UpsertAiPlatformRequest {
        @NotBlank public String providerCode;
        @NotBlank public String displayName;
        public String baseUrl;
        public String consoleBaseUrl;
        public String configJson;
        public String credentialJson;
        public boolean mergeCredentials;
    }
    public static class StatusRequest { public boolean enabled; }
}

package com.lianpayhub.web.admin;

import com.lianpayhub.security.AdminAccess;
import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.domain.ai.AppAiProviderSetting;
import com.lianpayhub.service.ai.AppAiProviderSettingAdminService;
import com.lianpayhub.service.ai.AiModelCatalogService;
import com.lianpayhub.service.ai.AiModelSelection.DefaultModel;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/api/app-ai-providers")
public class AdminAppAiProviderSettingController {
    private final AppAiProviderSettingAdminService service;
    private final AiModelCatalogService catalog;
    private final com.lianpayhub.service.ai.AiModelSelectionService selection;

    public AdminAppAiProviderSettingController(AppAiProviderSettingAdminService service, AiModelCatalogService catalog,
            com.lianpayhub.service.ai.AiModelSelectionService selection) {
        this.service = service;
        this.catalog = catalog;
        this.selection = selection;
    }

    @AdminAccess("channels.read")
    @GetMapping("/type-defaults")
    public ApiResponse<java.util.Map<String, DefaultModel>> typeDefaults(@RequestParam String appId) {
        return ApiResponse.ok(selection.typeDefaults(appId));
    }

    @AdminAccess("channels.update")
    @PutMapping("/type-defaults")
    public ApiResponse<java.util.Map<String, DefaultModel>> saveTypeDefaults(@RequestParam String appId,
            @RequestBody java.util.Map<String, DefaultModel> defaults) {
        return ApiResponse.ok(selection.saveTypeDefaults(appId, defaults));
    }

    @AdminAccess("channels.read")
    @GetMapping
    public ApiResponse<List<AppAiProviderSetting>> list(@RequestParam String appId) {
        return ApiResponse.ok(service.list(appId));
    }

    @AdminAccess("channels.read")
    @GetMapping("/models")
    public ApiResponse<List<java.util.Map<String, Object>>> models(@RequestParam String appId,
                                                                    @RequestParam Long platformId) {
        return ApiResponse.ok(catalog.list(appId, null, platformId));
    }

    @AdminAccess("channels.update")
    @PostMapping
    public ApiResponse<AppAiProviderSetting> upsert(@Valid @RequestBody UpsertRequest request) {
        return ApiResponse.ok(service.upsert(request.appId, request.platformId, request.providerCode, request.enabled,
                request.autoProvisionUserKey, request.defaultProvider, request.defaultQuotaUnits,
                request.dailyLimitUnits, request.keyGroupId, request.defaultModel));
    }

    public static class UpsertRequest {
        @NotBlank public String appId;
        public String providerCode;
        public Long platformId;
        public boolean enabled;
        public boolean autoProvisionUserKey;
        public boolean defaultProvider;
        public Long defaultQuotaUnits;
        public Long dailyLimitUnits;
        public String keyGroupId;
        public String defaultModel;
    }
}

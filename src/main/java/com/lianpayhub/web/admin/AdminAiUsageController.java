package com.lianpayhub.web.admin;

import com.lianpayhub.security.AdminAccess;
import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.service.ai.AiUsageAdminService;
import com.lianpayhub.service.ai.AiUsageFeatures;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/api/ai-usage")
public class AdminAiUsageController {
    private final AiUsageAdminService service;
    private final AiUsageFeatures features;
    public AdminAiUsageController(AiUsageAdminService service, AiUsageFeatures features) {
        this.service = service;
        this.features = features;
    }

    @AdminAccess("channels.read")
    @GetMapping("/feature-labels")
    public ApiResponse<Map<String, String>> featureLabels(@RequestParam String appId) {
        return ApiResponse.ok(features.get(appId));
    }

    @AdminAccess("channels.read")
    @GetMapping("/feature-totals")
    public ApiResponse<java.util.List<Map<String, Object>>> featureTotals(@RequestParam String appId,
            @RequestParam(required = false) String feature) {
        return ApiResponse.ok(service.featureTotals(appId, feature));
    }

    @AdminAccess("channels.update")
    @PutMapping("/feature-labels")
    public ApiResponse<Map<String, String>> saveFeatureLabels(@RequestParam String appId, @RequestBody Map<String, String> labels) {
        return ApiResponse.ok(features.save(appId, labels));
    }
    @io.swagger.v3.oas.annotations.Operation(summary = "分页查询 AI 扣费使用记录，含用户、APP、平台、模型和消耗点数")
    @AdminAccess("channels.read")
    @GetMapping
    public ApiResponse<Map<String, Object>> list(@RequestParam(required = false) String query,
            @RequestParam(required = false) Long platformId, @RequestParam(required = false) String appId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.list(query, platformId, appId, page, size));
    }
    @io.swagger.v3.oas.annotations.Operation(summary = "AI 使用记录详情，含可用的 token 用量与计费快照，不返回对话正文或密钥")
    @AdminAccess("channels.read")
    @GetMapping("/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable Long id) { return ApiResponse.ok(service.detail(id)); }
}

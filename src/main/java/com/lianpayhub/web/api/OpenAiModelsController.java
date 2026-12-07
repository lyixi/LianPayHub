package com.lianpayhub.web.api;

import com.lianpayhub.service.ai.AiModelSelectionService;
import com.lianpayhub.service.app.AppService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class OpenAiModelsController {
    private final AiModelSelectionService modelCatalog;
    private final AppService appService;

    public OpenAiModelsController(AiModelSelectionService modelCatalog, AppService appService) {
        this.modelCatalog = modelCatalog;
        this.appService = appService;
    }

    @io.swagger.v3.oas.annotations.Operation(summary = "OpenAI 格式的 APP 默认平台模型与价格列表；支持显式选择平台")
    @GetMapping("/v1/models")
    public Map<String, Object> models(@RequestParam String appId,
                    @RequestParam(required = false) String providerCode,
                    @RequestParam(required = false) Long platformId,
                    @RequestParam(required = false) String type) {
        appService.requireEnabledApp(appId);
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("object", "list");
        response.put("data", modelCatalog.listModels(appId, providerCode, platformId, type));
        return response;
    }
}

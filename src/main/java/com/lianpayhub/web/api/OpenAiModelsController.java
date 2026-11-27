package com.lianpayhub.web.api;

import com.lianpayhub.service.ai.AiModelCatalogService;
import com.lianpayhub.service.app.AppService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class OpenAiModelsController {
    private final AiModelCatalogService modelCatalog;
    private final AppService appService;

    public OpenAiModelsController(AiModelCatalogService modelCatalog, AppService appService) {
        this.modelCatalog = modelCatalog;
        this.appService = appService;
    }

    @GetMapping("/v1/models")
    public Map<String, Object> models(@RequestParam String appId,
                    @RequestParam(required = false) String providerCode,
                    @RequestParam(required = false) Long platformId,
                    @RequestParam(required = false) String type) {
        appService.requireEnabledApp(appId);
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("object", "list");
        response.put("data", modelCatalog.list(appId, providerCode, platformId, type));
        return response;
    }
}

package com.lianpayhub.web.api;

import com.lianpayhub.security.AppUserPrincipal;
import com.lianpayhub.service.ai.AiModelCatalogService;
import com.lianpayhub.service.security.AppUserAccessService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class OpenAiModelsController {
    private final AiModelCatalogService modelCatalog;
    private final AppUserAccessService appUserAccessService;

    public OpenAiModelsController(AiModelCatalogService modelCatalog, AppUserAccessService appUserAccessService) {
        this.modelCatalog = modelCatalog;
        this.appUserAccessService = appUserAccessService;
    }

    @GetMapping("/v1/models")
    public Map<String, Object> models(@RequestParam String appId,
                    @RequestParam(required = false) String providerCode,
                    @RequestParam(required = false) Long platformId,
                    @AuthenticationPrincipal AppUserPrincipal principal) {
        appUserAccessService.requireUserAccessWhenNeeded(appId, principal == null ? null : principal.getUserId(), principal);
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("object", "list");
        response.put("data", modelCatalog.list(appId, providerCode, platformId));
        return response;
    }
}

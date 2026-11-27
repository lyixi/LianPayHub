package com.lianpayhub.web.api;

import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.security.AppUserPrincipal;
import com.lianpayhub.service.ai.AiGatewayService;
import com.lianpayhub.service.ai.AiChatIdempotencyService;
import com.lianpayhub.service.ai.AiChatResult;
import com.lianpayhub.service.ai.AiChatRequestStatus;
import com.lianpayhub.service.ai.AiModelCatalogService;
import com.lianpayhub.service.ai.AiPointService;
import com.lianpayhub.service.security.AppUserAccessService;
import javax.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai")
public class AiGatewayController {
    private final AiGatewayService aiGatewayService;
    private final AppUserAccessService appUserAccessService;
    private final AiPointService aiPointService;
    private final AiModelCatalogService aiModelCatalogService;
    private final AiChatIdempotencyService chatIdempotencyService;

    public AiGatewayController(AiGatewayService aiGatewayService, AppUserAccessService appUserAccessService,
                               AiPointService aiPointService, AiModelCatalogService aiModelCatalogService,
                               AiChatIdempotencyService chatIdempotencyService) {
        this.aiGatewayService = aiGatewayService;
        this.appUserAccessService = appUserAccessService;
        this.aiPointService = aiPointService;
        this.aiModelCatalogService = aiModelCatalogService;
        this.chatIdempotencyService = chatIdempotencyService;
    }

    @GetMapping("/models")
    public ApiResponse<java.util.Map<String, Object>> models(@RequestParam String appId,
                    @RequestParam(required = false) String providerCode,
                    @RequestParam(required = false) Long platformId,
                    @AuthenticationPrincipal AppUserPrincipal principal) {
        appUserAccessService.requireUserAccessWhenNeeded(appId, principal == null ? null : principal.getUserId(), principal);
        java.util.List<java.util.Map<String, Object>> models = aiModelCatalogService.list(appId, providerCode, platformId);
        java.util.Map<String, Object> result = new java.util.LinkedHashMap<String, Object>();
        result.put("object", "list");
        result.put("data", models);
        return ApiResponse.ok(result);
    }

    @PostMapping("/chat")
    public ApiResponse<AiChatResult> chat(@Valid @RequestBody AiChatRequest request,
                                          @RequestHeader("Idempotency-Key") String idempotencyKey,
                                          @AuthenticationPrincipal AppUserPrincipal principal) {
        if (principal == null || principal.getUserId() == null) throw new com.lianpayhub.common.error.BusinessException(
                com.lianpayhub.common.error.ErrorCode.FORBIDDEN, "请先登录");
        appUserAccessService.requireUserAccessWhenNeeded(request.appId(), principal == null ? null : principal.getUserId(), principal);
        return ApiResponse.ok(chatIdempotencyService.chat(principal.getUserId(), request, idempotencyKey));
    }

    @GetMapping("/chat/requests/{requestId}")
    public ApiResponse<AiChatRequestStatus> chatRequestStatus(@PathVariable String requestId,
                                                               @RequestParam String appId,
                                                               @AuthenticationPrincipal AppUserPrincipal principal) {
        appUserAccessService.requireUserAccessWhenNeeded(appId, principal.getUserId(), principal);
        return ApiResponse.ok(chatIdempotencyService.status(principal.getUserId(), appId, requestId));
    }

    @GetMapping("/chat/requests")
    public ApiResponse<AiChatRequestStatus> chatRequestStatusByKey(@RequestParam String appId,
                                                                   @RequestHeader("Idempotency-Key") String key,
                                                                   @AuthenticationPrincipal AppUserPrincipal principal) {
        appUserAccessService.requireUserAccessWhenNeeded(appId, principal.getUserId(), principal);
        return ApiResponse.ok(chatIdempotencyService.statusByKey(principal.getUserId(), appId, key));
    }
    @PostMapping("/acedata/invoke")
    public ApiResponse<Object> aceData(@Valid @RequestBody AceDataRequest request,
                                      @AuthenticationPrincipal AppUserPrincipal principal) {
        appUserAccessService.requireUserAccessWhenNeeded(request.appId, principal == null ? null : principal.getUserId(), principal);
        return ApiResponse.ok(aiGatewayService.aceData(principal == null ? null : principal.getUserId(), request.appId, request.platformId, request.operation, request.parameters));
    }

    @GetMapping("/points")
    public ApiResponse<com.lianpayhub.service.ai.AiPointsSummary> points(@RequestParam String appId,
                                      @AuthenticationPrincipal AppUserPrincipal principal) {
        if (principal == null || principal.getUserId() == null) throw new com.lianpayhub.common.error.BusinessException(
                com.lianpayhub.common.error.ErrorCode.FORBIDDEN, "请先登录");
        appUserAccessService.requireUserAccessWhenNeeded(appId, principal.getUserId(), principal);
        return ApiResponse.ok(aiPointService.summary(principal.getUserId(), appId));
    }

    @GetMapping("/points/transactions")
    public ApiResponse<org.springframework.data.domain.Page<com.lianpayhub.service.ai.AiPointTransaction>> pointTransactions(
            @RequestParam String appId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal AppUserPrincipal principal) {
        if (principal == null || principal.getUserId() == null) throw new com.lianpayhub.common.error.BusinessException(
                com.lianpayhub.common.error.ErrorCode.FORBIDDEN, "请先登录");
        appUserAccessService.requireUserAccessWhenNeeded(appId, principal.getUserId(), principal);
        return ApiResponse.ok(aiPointService.transactions(principal.getUserId(), page, size));
    }

    public static class AceDataRequest {
        @javax.validation.constraints.NotBlank public String appId;
        @javax.validation.constraints.NotBlank public String operation;
        public Long platformId;
        public java.util.Map<String, Object> parameters;
    }

}

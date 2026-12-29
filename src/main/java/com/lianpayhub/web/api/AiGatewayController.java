package com.lianpayhub.web.api;

import com.lianpayhub.security.AppScopedRequest;
import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.security.AppUserPrincipal;
import com.lianpayhub.service.ai.AiInvokeRequests;
import com.lianpayhub.service.ai.AiChatIdempotencyService;
import com.lianpayhub.service.ai.AiChatResult;
import com.lianpayhub.service.ai.AiChatRequestStatus;
import com.lianpayhub.service.ai.AiEmbeddingIdempotencyService;
import com.lianpayhub.service.ai.AiEmbeddingResult;
import com.lianpayhub.service.ai.AiEmbeddingRequestStatus;
import com.lianpayhub.service.ai.AiModelSelection;
import com.lianpayhub.service.ai.AiModelSelectionService;
import com.lianpayhub.service.ai.AiPointService;
import com.lianpayhub.service.ai.PointBenefitService;
import com.lianpayhub.service.security.AppUserAccessService;
import com.lianpayhub.service.app.AppService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai")
public class AiGatewayController {
    private final AppUserAccessService appUserAccessService;
    private final AiPointService aiPointService;
    private final AiChatIdempotencyService chatIdempotencyService;
    private final AiModelSelectionService modelSelectionService;
    private final AiEmbeddingIdempotencyService embeddingService;
    private final AppService appService;
    private final AiInvokeRequests invokeRequests;
    private final PointBenefitService pointBenefits;

    public AiGatewayController(AppUserAccessService appUserAccessService,
                               AiPointService aiPointService,
                               AiChatIdempotencyService chatIdempotencyService,
                               AiModelSelectionService modelSelectionService,
                               AiEmbeddingIdempotencyService embeddingService, AppService appService,
                               AiInvokeRequests invokeRequests, PointBenefitService pointBenefits) {
        this.appUserAccessService = appUserAccessService;
        this.aiPointService = aiPointService;
        this.chatIdempotencyService = chatIdempotencyService;
        this.modelSelectionService = modelSelectionService;
        this.embeddingService = embeddingService;
        this.appService = appService;
        this.invokeRequests = invokeRequests;
        this.pointBenefits = pointBenefits;
    }

    @io.swagger.v3.oas.annotations.Operation(summary = "获取 APP 默认 AI 平台的模型与价格；可显式指定 platformId 或 providerCode 切换平台")
    @GetMapping("/models")
    public ApiResponse<java.util.Map<String, Object>> models(@RequestParam String appId,
                    @RequestParam(required = false) String providerCode,
                    @RequestParam(required = false) Long platformId,
                    @RequestParam(required = false) String type) {
        appService.requireEnabledApp(appId);
        java.util.List<java.util.Map<String, Object>> models = modelSelectionService.listModels(appId, providerCode, platformId, type);
        java.util.Map<String, Object> result = new java.util.LinkedHashMap<String, Object>();
        result.put("object", "list");
        result.put("data", models);
        return ApiResponse.ok(result);
    }

    @PostMapping("/chat")
    public ApiResponse<AiChatResult> chat(@Valid @RequestBody AiChatRequest request,
                                          @RequestHeader("Idempotency-Key") String idempotencyKey,
                                          @AuthenticationPrincipal AppUserPrincipal principal) {
        requireAiAccess(request.appId(), principal);
        return ApiResponse.ok(chatIdempotencyService.chat(principal.getUserId(), request, idempotencyKey));
    }

    @GetMapping("/chat/requests/{requestId}")
    public ApiResponse<AiChatRequestStatus> chatRequestStatus(@PathVariable String requestId,
                                                               @RequestParam String appId,
                                                               @AuthenticationPrincipal AppUserPrincipal principal) {
        requireAiAccess(appId, principal);
        return ApiResponse.ok(chatIdempotencyService.status(principal.getUserId(), appId, requestId));
    }

    @PostMapping("/embeddings")
    public ApiResponse<AiEmbeddingResult> embeddings(@Valid @RequestBody AiEmbeddingRequest request,
            @RequestHeader("Idempotency-Key") String key, @AuthenticationPrincipal AppUserPrincipal principal) {
        requireAiAccess(request.getAppId(), principal);
        return ApiResponse.ok(embeddingService.embed(principal.getUserId(), request, key));
    }

    @GetMapping("/embeddings/requests")
    public ApiResponse<AiEmbeddingRequestStatus> embeddingRequest(@RequestParam String appId,
            @RequestHeader("Idempotency-Key") String key, @AuthenticationPrincipal AppUserPrincipal principal) {
        requireAiAccess(appId, principal);
        return ApiResponse.ok(embeddingService.status(principal.getUserId(), appId, key));
    }

    @GetMapping("/chat/requests")
    public ApiResponse<AiChatRequestStatus> chatRequestStatusByKey(@RequestParam String appId,
                                                                   @RequestHeader("Idempotency-Key") String key,
                                                                   @AuthenticationPrincipal AppUserPrincipal principal) {
        requireAiAccess(appId, principal);
        return ApiResponse.ok(chatIdempotencyService.statusByKey(principal.getUserId(), appId, key));
    }
    @GetMapping("/platforms")
    public ApiResponse<java.util.List<java.util.Map<String, Object>>> platforms(@RequestParam String appId) {
        appService.requireEnabledApp(appId);
        return ApiResponse.ok(modelSelectionService.listPlatforms(appId));
    }

    @PostMapping({"/invoke", "/acedata/invoke"})
    public ApiResponse<Object> aceData(@Valid @RequestBody AceDataRequest request,
                                      @RequestHeader(value = "Idempotency-Key", required = false) String key,
                                      @AuthenticationPrincipal AppUserPrincipal principal) {
        requireAiAccess(request.appId, principal);
        return ApiResponse.ok(invokeRequests.invoke(principal.getUserId(), request.appId, request.platformId,
                request.operation, request.parameters, request.feature, key));
    }

    @GetMapping("/invoke/requests")
    public ApiResponse<java.util.Map<String, Object>> invokeStatus(@RequestParam String appId,
            @RequestHeader("Idempotency-Key") String key, @AuthenticationPrincipal AppUserPrincipal principal) {
        requireAiAccess(appId, principal);
        return ApiResponse.ok(invokeRequests.status(principal.getUserId(), appId, key));
    }

    @GetMapping("/points")
    public ApiResponse<com.lianpayhub.service.ai.AiPointsSummary> points(@RequestParam String appId,
                                      @AuthenticationPrincipal AppUserPrincipal principal) {
        if (principal == null || principal.getUserId() == null) throw new com.lianpayhub.common.error.BusinessException(
                com.lianpayhub.common.error.ErrorCode.FORBIDDEN, "请先登录");
        appUserAccessService.requireUserAccessWhenNeeded(appId, principal.getUserId(), principal);
        return ApiResponse.ok(aiPointService.summary(principal.getUserId(), appId));
    }

    @GetMapping("/points/benefits")
    public ApiResponse<java.util.List<PointBenefitService.PeriodStatus>> pointBenefits(@RequestParam String appId,
            @AuthenticationPrincipal AppUserPrincipal principal) {
        requireAiAccess(appId, principal);
        return ApiResponse.ok(pointBenefits.status(principal.getUserId(), appId));
    }

    @PostMapping("/points/benefits/{period}/claim")
    public ApiResponse<PointBenefitService.PeriodStatus> claimPointBenefit(@RequestParam String appId,
            @PathVariable String period, @AuthenticationPrincipal AppUserPrincipal principal) {
        requireAiAccess(appId, principal);
        return ApiResponse.ok(pointBenefits.claim(principal.getUserId(), appId, PointBenefitService.Period.parse(period)));
    }

    @GetMapping("/model-preference")
    public ApiResponse<AiModelSelection> modelPreference(@AuthenticationPrincipal AppUserPrincipal principal) {
        requireUser(principal);
        appUserAccessService.requireUserAccessWhenNeeded(principal.getAppId(), principal.getUserId(), principal);
        return ApiResponse.ok(modelSelectionService.describe(principal.getUserId(), principal.getAppId()));
    }

    @PutMapping("/model-preference")
    public ApiResponse<AiModelSelection> saveModelPreference(@Valid @RequestBody ModelPreferenceRequest request,
                                                              @AuthenticationPrincipal AppUserPrincipal principal) {
        requireUser(principal);
        appUserAccessService.requireUserAccessWhenNeeded(principal.getAppId(), principal.getUserId(), principal);
        return ApiResponse.ok(modelSelectionService.savePreference(principal.getUserId(), principal.getAppId(),
                request.model, request.platformId));
    }

    @DeleteMapping("/model-preference")
    public ApiResponse<AiModelSelection> clearModelPreference(@AuthenticationPrincipal AppUserPrincipal principal) {
        requireUser(principal);
        appUserAccessService.requireUserAccessWhenNeeded(principal.getAppId(), principal.getUserId(), principal);
        return ApiResponse.ok(modelSelectionService.savePreference(principal.getUserId(), principal.getAppId(), null, null));
    }

    @GetMapping("/points/transactions")
    public ApiResponse<org.springframework.data.domain.Page<com.lianpayhub.service.ai.AiPointTransaction>> pointTransactions(
            @RequestParam String appId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal AppUserPrincipal principal) {
        if (principal == null || principal.getUserId() == null) throw new com.lianpayhub.common.error.BusinessException(
                com.lianpayhub.common.error.ErrorCode.FORBIDDEN, "请先登录");
        appUserAccessService.requireUserAccessWhenNeeded(appId, principal.getUserId(), principal);
        return ApiResponse.ok(aiPointService.transactions(principal.getUserId(), appId, page, size));
    }

    public static class AceDataRequest implements AppScopedRequest {
        @Override public String appId() { return appId; }
        @jakarta.validation.constraints.NotBlank
        @jakarta.validation.constraints.Size(max = 64) public String appId;
        @io.swagger.v3.oas.annotations.media.Schema(description = "可选功能路径", example = "jurnal/parse")
        public String feature;
        @jakarta.validation.constraints.NotBlank public String operation;
        public Long platformId;
        public java.util.Map<String, Object> parameters;
    }

    public static class ModelPreferenceRequest {
        @jakarta.validation.constraints.Size(max = 191) public String model;
        public Long platformId;
    }

    private void requireUser(AppUserPrincipal principal) {
        if (principal == null || principal.getUserId() == null)
            throw new com.lianpayhub.common.error.BusinessException(
                    com.lianpayhub.common.error.ErrorCode.FORBIDDEN, "请先登录");
    }

    private void requireAiAccess(String appId, AppUserPrincipal principal) {
        requireUser(principal);
        if (!appId.equals(principal.getAppId()))
            throw new com.lianpayhub.common.error.BusinessException(
                    com.lianpayhub.common.error.ErrorCode.FORBIDDEN, "请求 APP 与登录会话不匹配");
        appUserAccessService.requireUserAccessWhenNeeded(appId, principal.getUserId(), principal);
    }

}

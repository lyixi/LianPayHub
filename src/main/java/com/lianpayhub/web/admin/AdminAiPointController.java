package com.lianpayhub.web.admin;

import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.repository.UserInfoRepository;
import com.lianpayhub.repository.AppInfoRepository;
import com.lianpayhub.service.ai.AiPointService;
import com.lianpayhub.service.ai.AiPointTransaction;
import com.lianpayhub.service.ai.AiPointsSummary;
import javax.validation.Valid;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;
import org.springframework.data.domain.Page;

@RestController
@RequestMapping("/admin/ai-points")
public class AdminAiPointController {
    private final AiPointService pointService;
    private final UserInfoRepository users;
    private final AppInfoRepository apps;

    public AdminAiPointController(AiPointService pointService, UserInfoRepository users, AppInfoRepository apps) {
        this.pointService = pointService; this.users = users; this.apps = apps;
    }

    @GetMapping("/users/{userId}")
    public ApiResponse<AiPointsSummary> userPoints(@PathVariable Long userId) {
        if (!users.existsById(userId)) throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
        return ApiResponse.ok(pointService.summary(userId));
    }

    @GetMapping("/users/{userId}/transactions")
    public ApiResponse<Page<AiPointTransaction>> userTransactions(@PathVariable Long userId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        if (!users.existsById(userId)) throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
        return ApiResponse.ok(pointService.transactions(userId, page, size));
    }

    @PostMapping("/grant")
    public ApiResponse<GrantResult> grant(@Valid @RequestBody GrantRequest request) {
        if (!users.existsById(request.userId)) throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
        if (!apps.existsByAppId(request.appId)) throw new BusinessException(ErrorCode.NOT_FOUND, "APP 不存在");
        long balance = pointService.grant(request.userId, request.appId, request.points,
                request.requestKey, "ADMIN_GRANT");
        return ApiResponse.ok(new GrantResult(balance));
    }

    @PostMapping("/adjust")
    public ApiResponse<GrantResult> adjust(@Valid @RequestBody AdjustRequest request) {
        if (!users.existsById(request.userId)) throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
        long balance = pointService.adjust(request.userId, request.appId, request.deltaPoints,
                request.requestKey, request.reason);
        return ApiResponse.ok(new GrantResult(balance));
    }

    public static class GrantRequest {
        @NotNull public Long userId;
        @NotBlank public String appId;
        @Min(1) public long points;
        public String requestKey;
    }
    public static class GrantResult {
        private final long balancePoints;
        public GrantResult(long balancePoints) { this.balancePoints = balancePoints; }
        public long getBalancePoints() { return balancePoints; }
    }
    public static class AdjustRequest {
        @NotNull public Long userId;
        public String appId;
        @NotNull public Long deltaPoints;
        @NotBlank @Size(max = 160) public String reason;
        @NotBlank public String requestKey;
    }
}

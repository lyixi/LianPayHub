package com.lianpayhub.web.admin;

import com.lianpayhub.security.AdminAccess;
import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.repository.UserInfoRepository;
import com.lianpayhub.repository.AppInfoRepository;
import com.lianpayhub.service.ai.AiPointService;
import com.lianpayhub.service.ai.PointBenefitService;
import com.lianpayhub.domain.ai.PointBenefits;
import com.lianpayhub.service.ai.AiPointTransaction;
import com.lianpayhub.service.ai.AiPointsSummary;
import java.math.BigDecimal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;
import org.springframework.data.domain.Page;

@RestController
@RequestMapping("/admin/api/ai-points")
public class AdminAiPointController {
    private final AiPointService pointService;
    private final UserInfoRepository users;
    private final AppInfoRepository apps;
    private final PointBenefitService pointBenefits;

    public AdminAiPointController(AiPointService pointService, UserInfoRepository users, AppInfoRepository apps,
                                  PointBenefitService pointBenefits) {
        this.pointService = pointService; this.users = users; this.apps = apps;
        this.pointBenefits = pointBenefits;
    }

    @AdminAccess("commerce.read")
    @GetMapping("/benefit-defaults")
    public ApiResponse<PointBenefits> benefitDefaults() {
        return ApiResponse.ok(pointBenefits.sharedDefaults());
    }

    @AdminAccess("commerce.update")
    @PutMapping("/benefit-defaults")
    public ApiResponse<PointBenefits> saveBenefitDefaults(@Valid @RequestBody PointBenefits request) {
        return ApiResponse.ok(pointBenefits.saveSharedDefaults(request));
    }

    @AdminAccess("users.read")
    @GetMapping("/users/{userId}")
    public ApiResponse<AiPointsSummary> userPoints(@PathVariable Long userId) {
        if (!users.existsById(userId)) throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
        return ApiResponse.ok(pointService.summary(userId));
    }

    @AdminAccess("users.read")
    @GetMapping("/users/{userId}/transactions")
    public ApiResponse<Page<AiPointTransaction>> userTransactions(@PathVariable Long userId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        if (!users.existsById(userId)) throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
        return ApiResponse.ok(pointService.transactions(userId, page, size));
    }

    @AdminAccess("users.create")
    @PostMapping("/grant")
    public ApiResponse<GrantResult> grant(@Valid @RequestBody GrantRequest request) {
        if (!users.existsById(request.userId)) throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
        if (!apps.existsByAppId(request.appId)) throw new BusinessException(ErrorCode.NOT_FOUND, "APP 不存在");
        BigDecimal balance = pointService.grant(request.userId, request.appId, request.points,
                request.requestKey, "ADMIN_GRANT");
        return ApiResponse.ok(new GrantResult(balance));
    }

    @AdminAccess("users.update")
    @PostMapping("/adjust")
    public ApiResponse<GrantResult> adjust(@Valid @RequestBody AdjustRequest request) {
        if (!users.existsById(request.userId)) throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
        BigDecimal balance = pointService.adjust(request.userId, request.appId, request.deltaPoints,
                request.requestKey, request.reason);
        return ApiResponse.ok(new GrantResult(balance));
    }

    public static class GrantRequest {
        @NotNull public Long userId;
        @NotBlank public String appId;
        @NotNull @DecimalMin("0.000001") @Digits(integer = 18, fraction = 6) public BigDecimal points;
        public String requestKey;
    }
    public static class GrantResult {
        private final BigDecimal balancePoints;
        public GrantResult(BigDecimal balancePoints) { this.balancePoints = balancePoints; }
        public BigDecimal getBalancePoints() { return balancePoints; }
    }
    public static class AdjustRequest {
        @NotNull public Long userId;
        public String appId;
        @NotNull @Digits(integer = 18, fraction = 6) public BigDecimal deltaPoints;
        @NotBlank @Size(max = 160) public String reason;
        @NotBlank public String requestKey;
    }
}

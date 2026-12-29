package com.lianpayhub.web.admin;

import com.lianpayhub.security.AdminAccess;
import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.domain.device.DeviceInfo;
import com.lianpayhub.domain.launch.LaunchRecord;
import com.lianpayhub.domain.member.MemberInfo;
import com.lianpayhub.domain.member.MemberSubjectType;
import com.lianpayhub.domain.payment.PaymentOrder;
import com.lianpayhub.domain.payment.PaymentCallbackLog;
import com.lianpayhub.domain.payment.PaymentRefund;
import com.lianpayhub.domain.user.UserInfo;
import com.lianpayhub.domain.user.UserStatus;
import com.lianpayhub.domain.adapter.AdapterReport;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.repository.*;
import com.lianpayhub.service.report.AnalyticsGranularity;
import com.lianpayhub.service.report.AnalyticsMetric;
import com.lianpayhub.service.report.AnalyticsReportService;
import com.lianpayhub.service.report.AnalyticsResult;
import com.lianpayhub.service.report.AdminOverviewResult;
import com.lianpayhub.service.report.AdminOverviewService;
import com.lianpayhub.service.report.AdminTrendService;
import com.lianpayhub.service.report.DailyTrendItem;
import com.lianpayhub.service.report.PaymentSummaryResult;
import com.lianpayhub.service.report.PaymentSummaryService;
import com.lianpayhub.service.admin.AdminAggregateService;
import com.lianpayhub.service.admin.AdminUserProfileResult;
import com.lianpayhub.service.admin.AdminUserProfileService;
import com.lianpayhub.service.member.GrantMemberCommand;
import com.lianpayhub.service.member.MemberService;
import com.lianpayhub.service.device.DeviceService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/api")
public class AdminDataController {

    private final UserInfoRepository userInfoRepository;
    private final DeviceInfoRepository deviceInfoRepository;
    private final DeviceCodeChangeLogRepository deviceCodeChangeLogRepository;
    private final MemberInfoRepository memberInfoRepository;
    private final PaymentOrderRepository paymentOrderRepository;
    private final PaymentCallbackLogRepository callbackLogRepository;
    private final PaymentRefundRepository refundRepository;
    private final LaunchRecordRepository launchRecordRepository;
    private final AdapterReportRepository adapterReportRepository;
    private final AdminOverviewService overviewService;
    private final AdminTrendService trendService;
    private final PaymentSummaryService paymentSummaryService;
    private final AnalyticsReportService analyticsReportService;
    private final MemberService memberService;
    private final DeviceService deviceService;
    private final AdminAggregateService adminAggregateService;
    private final AdminUserProfileService adminUserProfileService;
    private final PasswordEncoder passwordEncoder;

    public AdminDataController(UserInfoRepository userInfoRepository,
                               DeviceInfoRepository deviceInfoRepository,
                               DeviceCodeChangeLogRepository deviceCodeChangeLogRepository,
                               MemberInfoRepository memberInfoRepository,
                               PaymentOrderRepository paymentOrderRepository,
                               PaymentCallbackLogRepository callbackLogRepository,
                               PaymentRefundRepository refundRepository,
                               LaunchRecordRepository launchRecordRepository,
                               AdapterReportRepository adapterReportRepository,
                               AdminOverviewService overviewService,
                               AdminTrendService trendService,
                               PaymentSummaryService paymentSummaryService,
                               AnalyticsReportService analyticsReportService,
                               MemberService memberService,
                               DeviceService deviceService,
                               AdminAggregateService adminAggregateService,
                               AdminUserProfileService adminUserProfileService,
                               PasswordEncoder passwordEncoder) {
        this.userInfoRepository = userInfoRepository;
        this.deviceInfoRepository = deviceInfoRepository;
        this.deviceCodeChangeLogRepository = deviceCodeChangeLogRepository;
        this.memberInfoRepository = memberInfoRepository;
        this.paymentOrderRepository = paymentOrderRepository;
        this.callbackLogRepository = callbackLogRepository;
        this.refundRepository = refundRepository;
        this.launchRecordRepository = launchRecordRepository;
        this.adapterReportRepository = adapterReportRepository;
        this.overviewService = overviewService;
        this.trendService = trendService;
        this.paymentSummaryService = paymentSummaryService;
        this.analyticsReportService = analyticsReportService;
        this.memberService = memberService;
        this.deviceService = deviceService;
        this.adminAggregateService = adminAggregateService;
        this.adminUserProfileService = adminUserProfileService;
        this.passwordEncoder = passwordEncoder;
    }

    @AdminAccess("users.read")
    @GetMapping("/users")
    public ApiResponse<Page<UserInfo>> users(@RequestParam(defaultValue = "0") int page,
                                             @RequestParam(required = false) String appId,
                                             @RequestParam(required = false) String mobile,
                                             @RequestParam(required = false) String username,
                                             @RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) UserStatus status,
                                             @RequestParam(defaultValue = "id") String sortBy,
                                             @RequestParam(defaultValue = "desc") String sortDirection,
                                             @RequestParam(defaultValue = "20") int size) {
        if (!java.util.Arrays.asList("id", "createdAt", "lastLoginAt", "mobile", "username", "nickname").contains(sortBy)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "不支持的用户排序字段");
        }
        if (!"asc".equalsIgnoreCase(sortDirection) && !"desc".equalsIgnoreCase(sortDirection)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "排序方向必须是 asc 或 desc");
        }
        Sort.Direction direction = "asc".equalsIgnoreCase(sortDirection) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Sort sort = Sort.by(direction, sortBy);
        if (!"id".equals(sortBy)) sort = sort.and(Sort.by(direction, "id"));
        PageRequest pageRequest = AdminPagination.page(page, size, sort);
        Page<UserInfo> result = userInfoRepository.search(
                trimToNull(keyword),
                trimToNull(mobile),
                trimToNull(username),
                status,
                trimToNull(appId),
                pageRequest
        );
        return ApiResponse.ok(result);
    }

    @AdminAccess("users.update")
    @PatchMapping("/users/{id}/status")
    @org.springframework.transaction.annotation.Transactional
    public ApiResponse<UserInfo> changeUserStatus(@PathVariable Long id,
                                                  @jakarta.validation.Valid @RequestBody ChangeUserStatusRequest request) {
        UserInfo userInfo = userInfoRepository.lockById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "用户不存在"));
        UserStatus status = request.status();
        if (userInfo.getStatus() == UserStatus.DELETED || status == UserStatus.DELETED) {
            throw new BusinessException(ErrorCode.CONFLICT, "注销账号不可从状态管理修改");
        }
        if (userInfo.getStatus() != status) userInfo.changeStatus(status);
        return ApiResponse.ok(userInfoRepository.save(userInfo));
    }

    @AdminAccess("users.update")
    @PostMapping("/users/{id}/clear-freeze")
    @org.springframework.transaction.annotation.Transactional
    public ApiResponse<UserInfo> clearUserFreeze(@PathVariable Long id) {
        UserInfo user = userInfoRepository.lockById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "用户不存在"));
        if (user.getStatus() == UserStatus.DELETED) throw new BusinessException(ErrorCode.CONFLICT, "账号已注销");
        user.resetPasswordFailures();
        return ApiResponse.ok(user);
    }

    @AdminAccess("users.read")
    @GetMapping("/users/{id}")
    public ApiResponse<UserInfo> userDetail(@PathVariable Long id) {
        return ApiResponse.ok(userInfoRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "用户不存在")));
    }

    @AdminAccess({"apps.read", "devices.read", "members.read", "commerce.read", "users.read", "logs.read", "launches.read", "bindings.read"})
    @GetMapping("/users/{id}/profile")
    public ApiResponse<AdminUserProfileResult> userProfile(@PathVariable Long id) {
        return ApiResponse.ok(adminUserProfileService.profile(id));
    }

    @AdminAccess({"apps.read", "devices.read", "members.read", "commerce.read", "users.read", "logs.read", "launches.read", "bindings.read"})
    @GetMapping("/users/{id}/profile/records")
    public ApiResponse<Page<?>> userProfileRecords(@PathVariable Long id,
            @RequestParam String kind, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ApiResponse.ok(adminUserProfileService.records(id, kind, page, size));
    }

    @AdminAccess("users.update")
    @PutMapping("/users/{id}/profile")
    @org.springframework.transaction.annotation.Transactional
    public ApiResponse<UserInfo> updateUserProfile(@PathVariable Long id,
                                                   @jakarta.validation.Valid @RequestBody UpdateUserProfileAdminRequest request) {
        UserInfo userInfo = userInfoRepository.lockById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "用户不存在"));
        if (userInfo.getStatus() == UserStatus.DELETED) throw new BusinessException(ErrorCode.CONFLICT, "账号已注销");
        String mobile = requireText(request.mobile(), "手机号不能为空");
        String username = normalizeUsername(request.username());
        String nickname = trimToNull(request.nickname());
        userInfoRepository.findByAccountScopeAndMobile(userInfo.getAccountScope(), mobile)
                .filter(other -> !other.getId().equals(id))
                .ifPresent(other -> {
                    throw new BusinessException(ErrorCode.CONFLICT, "手机号已存在");
                });
        if (username != null) {
            userInfoRepository.findByAccountScopeAndUsername(userInfo.getAccountScope(), username)
                    .filter(other -> !other.getId().equals(id))
                    .ifPresent(other -> {
                        throw new BusinessException(ErrorCode.CONFLICT, "用户名已存在");
                    });
        }
        boolean mobileChanged = !mobile.equals(userInfo.getMobile());
        userInfo.updateProfile(mobile, username, nickname);
        if (mobileChanged) {
            userInfo.bumpTokenVersion();
        }
        return ApiResponse.ok(userInfoRepository.save(userInfo));
    }

    @AdminAccess("users.update")
    @PostMapping("/users/{id}/reset-password")
    @org.springframework.transaction.annotation.Transactional
    public ApiResponse<Void> resetUserPassword(@PathVariable Long id,
                                               @jakarta.validation.Valid @RequestBody ResetUserPasswordRequest request) {
        UserInfo userInfo = userInfoRepository.lockById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "用户不存在"));
        if (userInfo.getStatus() == UserStatus.DELETED) throw new BusinessException(ErrorCode.CONFLICT, "账号已注销");
        String password = request.password();
        if (password.length() < 8 || password.length() > 64) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "密码长度需为 8-64 位");
        }
        userInfo.setPasswordHash(passwordEncoder.encode(password));
        userInfo.requirePasswordReset();
        userInfoRepository.save(userInfo);
        return ApiResponse.ok();
    }

    @AdminAccess("devices.read")
    @GetMapping("/devices")
    public ApiResponse<Page<DeviceInfo>> devices(@RequestParam(required = false) String appId,
                                                 @RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) Long userId,
                                                 @RequestParam(required = false) String deviceCode,
                                                 @RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size) {
        PageRequest pageRequest = AdminPagination.page(page, size);
        if (keyword != null && !keyword.trim().isEmpty()) {
            String scope = appId == null || appId.trim().isEmpty() ? null : appId.trim();
            return ApiResponse.ok(deviceInfoRepository.searchByIdentifier(scope, keyword.trim(), pageRequest));
        }
        Page<DeviceInfo> result;
        if (appId == null || appId.trim().isEmpty()) {
            if (deviceCode != null && !deviceCode.trim().isEmpty()) {
                result = deviceInfoRepository.findByDeviceCode(deviceCode, pageRequest);
            } else {
                result = userId == null ? deviceInfoRepository.findAll(pageRequest)
                        : deviceInfoRepository.findByUserId(userId, pageRequest);
            }
        } else if (deviceCode != null && !deviceCode.trim().isEmpty()) {
            result = deviceInfoRepository.findByAppIdAndDeviceCode(appId, deviceCode, pageRequest);
        } else if (userId != null) {
            result = deviceInfoRepository.findByAppIdAndUserId(appId, userId, pageRequest);
        } else {
            result = deviceInfoRepository.findByAppId(appId, pageRequest);
        }
        return ApiResponse.ok(result);
    }

    @AdminAccess("devices.delete")
    @PostMapping("/devices/{id}/unbind")
    public ApiResponse<DeviceInfo> unbindDevice(@PathVariable Long id) {
        return ApiResponse.ok(deviceService.unbind(id));
    }

    @AdminAccess("devices.update")
    @PostMapping("/devices/{id}/blacklist")
    public ApiResponse<DeviceInfo> blacklistDevice(@PathVariable Long id) {
        return ApiResponse.ok(deviceService.blacklist(id));
    }

    @AdminAccess("devices.update")
    @PostMapping("/devices/{id}/unblacklist")
    public ApiResponse<DeviceInfo> unblacklistDevice(@PathVariable Long id) {
        return ApiResponse.ok(deviceService.unblacklist(id));
    }

    @AdminAccess("devices.update")
    @PostMapping("/devices/{id}/bind-user")
    public ApiResponse<DeviceInfo> bindDeviceUser(@PathVariable Long id,
                                                  @jakarta.validation.Valid @RequestBody BindDeviceUserRequest request) {
        return ApiResponse.ok(deviceService.bindUser(id, request.userId()));
    }

    @AdminAccess("devices.update")
    @PatchMapping("/devices/{id}/device-code")
    public ApiResponse<DeviceInfo> changeDeviceCode(@PathVariable Long id,
                                                    @jakarta.validation.Valid @RequestBody ChangeDeviceCodeRequest request,
                                                    @org.springframework.security.core.annotation.AuthenticationPrincipal com.lianpayhub.security.AdminPrincipal principal) {
        return ApiResponse.ok(deviceService.changeDeviceCode(
                id,
                request.deviceCode(),
                request.reason(),
                principal == null ? null : principal.getAdminId(),
                principal == null ? null : principal.getUsername()
        ));
    }

    @AdminAccess("members.read")
    @GetMapping("/members")
    public ApiResponse<Page<MemberInfo>> members(@RequestParam(required = false) String appId,
                                                 @RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size) {
        PageRequest pageRequest = AdminPagination.page(page, size);
        Page<MemberInfo> result = appId == null || appId.trim().isEmpty()
                ? memberInfoRepository.findAll(pageRequest)
                : memberInfoRepository.findByAppId(appId, pageRequest);
        return ApiResponse.ok(result);
    }

    @AdminAccess("members.read")
    @GetMapping("/members/{id}")
    public ApiResponse<MemberInfo> memberDetail(@PathVariable Long id) {
        return ApiResponse.ok(memberInfoRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "会员记录不存在")));
    }

    @AdminAccess("members.update")
    @PatchMapping("/members/{id}")
    public ApiResponse<MemberInfo> updateMembership(@PathVariable Long id,
            @jakarta.validation.Valid @RequestBody MembershipUpdate request) {
        return ApiResponse.ok(memberService.updateMembership(id, request.membershipType,
                request.membershipLevel, request.expireAt));
    }

    public static class MembershipUpdate {
        @jakarta.validation.constraints.NotNull
        @jakarta.validation.constraints.Pattern(regexp = "[a-zA-Z0-9_-]{1,64}")
        public String membershipType;
        @jakarta.validation.constraints.NotNull
        @jakarta.validation.constraints.Min(1)
        @jakarta.validation.constraints.Max(100)
        public Integer membershipLevel;
        @jakarta.validation.constraints.NotNull
        public java.time.LocalDateTime expireAt;
    }

    @AdminAccess("members.create")
    @PostMapping("/members/grant")
    public ApiResponse<MemberInfo> grantMember(@RequestBody GrantMemberRequest request) {
        if (request.subjectType() == MemberSubjectType.USER && request.userId() == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "赠送账号会员必须提供 userId");
        }
        if (request.subjectType() == MemberSubjectType.DEVICE && request.deviceId() == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "赠送设备会员必须提供 deviceId");
        }
        return ApiResponse.ok(memberService.grant(new GrantMemberCommand(
                request.appId(),
                request.subjectType(),
                request.userId(),
                request.deviceId(),
                request.packageId(),
                request.durationDays()
        )));
    }

    @AdminAccess("members.delete")
    @PostMapping("/members/{id}/cancel")
    public ApiResponse<MemberInfo> cancelMember(@PathVariable Long id) {
        return ApiResponse.ok(memberService.cancel(id));
    }

    @AdminAccess("commerce.read")
    @GetMapping("/orders")
    public ApiResponse<Page<PaymentOrder>> orders(@RequestParam(required = false) String appId,
                                                  @RequestParam(required = false) String keyword,
                                                  @RequestParam(required = false) String orderNo,
                                                  @RequestParam(required = false) String deviceCode,
                                                  @RequestParam(required = false) String tradeNo,
                                                  @RequestParam(required = false) String mobile,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        PageRequest pageRequest = AdminPagination.page(page, size);
        String searchText = firstText(keyword, orderNo, deviceCode, tradeNo, mobile);
        Page<PaymentOrder> result = searchText == null
                ? (appId == null || appId.trim().isEmpty()
                ? paymentOrderRepository.findAll(pageRequest)
                : paymentOrderRepository.findByAppId(appId, pageRequest))
                : paymentOrderRepository.search(trimToNull(appId), searchText, pageRequest);
        return ApiResponse.ok(result);
    }

    @AdminAccess("commerce.read")
    @GetMapping("/orders/{id}")
    public ApiResponse<PaymentOrder> orderDetail(@PathVariable Long id) {
        return ApiResponse.ok(paymentOrderRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "订单不存在")));
    }

    @AdminAccess("callbacks.read")
    @GetMapping("/payment-callbacks")
    public ApiResponse<Page<PaymentCallbackLog>> paymentCallbacks(@RequestParam(required = false) String appId,
                                                                  @RequestParam(required = false) Long orderId,
                                                                  @RequestParam(defaultValue = "0") int page,
                                                                  @RequestParam(defaultValue = "20") int size) {
        PageRequest pageRequest = AdminPagination.page(page, size);
        Page<PaymentCallbackLog> result;
        if (orderId != null) {
            result = callbackLogRepository.findByOrderId(orderId, pageRequest);
        } else if (appId != null && !appId.trim().isEmpty()) {
            result = callbackLogRepository.findByAppId(appId, pageRequest);
        } else {
            result = callbackLogRepository.findAll(pageRequest);
        }
        return ApiResponse.ok(result);
    }

    @AdminAccess("commerce.read")
    @GetMapping("/payment-refunds")
    public ApiResponse<Page<PaymentRefund>> paymentRefunds(@RequestParam(required = false) String appId,
                                                           @RequestParam(required = false) Long orderId,
                                                           @RequestParam(defaultValue = "0") int page,
                                                           @RequestParam(defaultValue = "20") int size) {
        PageRequest pageRequest = AdminPagination.page(page, size);
        Page<PaymentRefund> result;
        if (orderId != null) {
            result = refundRepository.findByOrderId(orderId, pageRequest);
        } else if (appId != null && !appId.trim().isEmpty()) {
            result = refundRepository.findByAppId(appId, pageRequest);
        } else {
            result = refundRepository.findAll(pageRequest);
        }
        return ApiResponse.ok(result);
    }

    @AdminAccess("launches.read")
    @GetMapping("/launch-records")
    public ApiResponse<Page<LaunchRecord>> launchRecords(@RequestParam(required = false) String appId,
                                                         @RequestParam(required = false) String keyword,
                                                         @RequestParam(required = false) Long deviceId,
                                                         @RequestParam(required = false) Long userId,
                                                         @RequestParam(defaultValue = "0") int page,
                                                         @RequestParam(defaultValue = "20") int size) {
        PageRequest pageRequest = AdminPagination.page(page, size);
        if (keyword != null && !keyword.trim().isEmpty()) {
            String scope = appId == null || appId.trim().isEmpty() ? null : appId.trim();
            return ApiResponse.ok(launchRecordRepository.searchByIdentifier(scope, keyword.trim(), pageRequest));
        }
        Page<LaunchRecord> result;
        if (appId == null || appId.trim().isEmpty()) {
            result = launchRecordRepository.findAll(pageRequest);
        } else if (deviceId != null) {
            result = launchRecordRepository.findByAppIdAndDeviceId(appId, deviceId, pageRequest);
        } else if (userId != null) {
            result = launchRecordRepository.findByAppIdAndUserId(appId, userId, pageRequest);
        } else {
            result = launchRecordRepository.findByAppId(appId, pageRequest);
        }
        return ApiResponse.ok(result);
    }

    @AdminAccess("adapter.read")
    @GetMapping("/adapter-reports")
    public ApiResponse<Page<AdapterReport>> adapterReports(@RequestParam(required = false) String appId,
                                                           @RequestParam(required = false) String sourceId,
                                                           @RequestParam(defaultValue = "0") int page,
                                                           @RequestParam(defaultValue = "20") int size) {
        PageRequest pageRequest = AdminPagination.page(page, size);
        Page<AdapterReport> result;
        if (appId == null || appId.trim().isEmpty()) {
            result = adapterReportRepository.findAll(pageRequest);
        } else if (sourceId != null && !sourceId.trim().isEmpty()) {
            result = adapterReportRepository.findByAppIdAndSourceId(appId, sourceId, pageRequest);
        } else {
            result = adapterReportRepository.findByAppId(appId, pageRequest);
        }
        return ApiResponse.ok(result);
    }

    @AdminAccess("adapter.read")
    @GetMapping("/adapter-reports/{id}")
    public ApiResponse<AdapterReport> adapterReportDetail(@PathVariable Long id) {
        return ApiResponse.ok(adapterReportRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "适配上报不存在")));
    }

    @AdminAccess("adapter.update")
    @PostMapping("/adapter-reports/{id}/mark-processed")
    public ApiResponse<AdapterReport> markAdapterProcessed(@PathVariable Long id) {
        AdapterReport report = adapterReportRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "适配上报不存在"));
        report.markProcessed();
        return ApiResponse.ok(adapterReportRepository.save(report));
    }

    @AdminAccess("adapter.update")
    @PostMapping("/adapter-reports/{id}/mark-failed")
    public ApiResponse<AdapterReport> markAdapterFailed(@PathVariable Long id) {
        AdapterReport report = adapterReportRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "适配上报不存在"));
        report.markFailed();
        return ApiResponse.ok(adapterReportRepository.save(report));
    }

    @AdminAccess("devices.read")
    @GetMapping("/devices/{id}")
    public ApiResponse<DeviceInfo> deviceDetail(@PathVariable Long id) {
        return ApiResponse.ok(deviceInfoRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "设备不存在")));
    }

    @AdminAccess({"apps.read", "devices.read", "members.read", "commerce.read", "users.read", "logs.read", "launches.read", "bindings.read"})
    @GetMapping("/devices/{id}/aggregate")
    public ApiResponse<DeviceAggregateResult> deviceAggregate(@PathVariable Long id) {
        return ApiResponse.ok(adminAggregateService.deviceAggregate(id));
    }

    @AdminAccess("devices.read")
    @GetMapping("/devices/{id}/device-code-logs")
    public ApiResponse<Page<com.lianpayhub.domain.device.DeviceCodeChangeLog>> deviceCodeLogs(@PathVariable Long id,
                                                                                              @RequestParam(defaultValue = "0") int page,
                                                                                              @RequestParam(defaultValue = "20") int size) {
        deviceInfoRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "设备不存在"));
        return ApiResponse.ok(deviceCodeChangeLogRepository.findByDeviceId(id, AdminPagination.page(page, size)));
    }

    @AdminAccess("launches.read")
    @GetMapping("/launch-records/{id}")
    public ApiResponse<LaunchRecord> launchRecordDetail(@PathVariable Long id) {
        return ApiResponse.ok(launchRecordRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "启动记录不存在")));
    }

    @AdminAccess("dashboard.read")
    @GetMapping("/reports/overview")
    public ApiResponse<AdminOverviewResult> overview(@RequestParam(required = false) String appId) {
        return ApiResponse.ok(overviewService.overview(trimToNull(appId)));
    }

    @AdminAccess("dashboard.read")
    @GetMapping("/reports/trend")
    public ApiResponse<java.util.List<DailyTrendItem>> trend(@RequestParam(defaultValue = "14") int days,
                                                             @RequestParam(required = false) String appId) {
        return ApiResponse.ok(trendService.dailyTrend(days, trimToNull(appId)));
    }

    @AdminAccess("dashboard.read")
    @GetMapping("/reports/payment-summary")
    public ApiResponse<PaymentSummaryResult> paymentSummary(@RequestParam(required = false) String appId) {
        return ApiResponse.ok(paymentSummaryService.summary(trimToNull(appId)));
    }

    @AdminAccess("dashboard.read")
    @GetMapping("/reports/analytics")
    public ApiResponse<AnalyticsResult> analytics(@RequestParam(defaultValue = "DAY") AnalyticsGranularity granularity,
                                                  @RequestParam(defaultValue = "ORDER_COUNT") AnalyticsMetric metric,
                                                  @RequestParam(required = false) String appId,
                                                  @RequestParam(defaultValue = "30") int periods) {
        return ApiResponse.ok(analyticsReportService.analytics(granularity, metric, appId, periods));
    }

    private String firstText(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            String trimmed = trimToNull(value);
            if (trimmed != null) {
                return trimmed;
            }
        }
        return null;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String requireText(String value, String message) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, message);
        }
        return trimmed;
    }

    private String normalizeUsername(String username) {
        String value = trimToNull(username);
        if (value == null) {
            return null;
        }
        String normalized = value.toLowerCase(java.util.Locale.ROOT);
        if (!normalized.matches("^[a-z0-9_][a-z0-9_.-]{2,31}$")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "用户名需为 3-32 位字母、数字、点、横线或下划线");
        }
        return normalized;
    }

}

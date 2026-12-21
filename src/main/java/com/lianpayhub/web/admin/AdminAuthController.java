package com.lianpayhub.web.admin;

import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.security.AdminPrincipal;
import com.lianpayhub.service.admin.AdminAuthService;
import com.lianpayhub.service.admin.AdminLoginResult;
import javax.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/auth")
public class AdminAuthController {

    private final AdminAuthService adminAuthService;
    private final com.lianpayhub.service.rate.RateLimitService rates;
    private final com.lianpayhub.security.ClientIpResolver ips;

    public AdminAuthController(AdminAuthService adminAuthService, com.lianpayhub.service.rate.RateLimitService rates,
                               com.lianpayhub.security.ClientIpResolver ips) {
        this.adminAuthService = adminAuthService;
        this.rates = rates;
        this.ips = ips;
    }

    @PostMapping("/login")
    public ApiResponse<AdminLoginResult> login(@Valid @RequestBody AdminLoginRequest request,
                                               javax.servlet.http.HttpServletRequest httpRequest) {
        rates.requireWithinLimit("admin-login:" + ips.resolve(httpRequest), 60, java.time.Duration.ofMinutes(5));
        return ApiResponse.ok(adminAuthService.login(request.username(), request.password()));
    }

    @GetMapping("/me")
    public ApiResponse<AdminProfileResult> me(@AuthenticationPrincipal AdminPrincipal principal) {
        return ApiResponse.ok(new AdminProfileResult(principal.getAdminId(), principal.getUsername()));
    }
}

package com.lianpayhub.web.admin;

import com.lianpayhub.security.AdminAccess;
import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.security.AdminPrincipal;
import com.lianpayhub.service.admin.AdminUserResult;
import com.lianpayhub.service.admin.AdminUserService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/api/admin-users")
public class AdminUserController {

    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    @AdminAccess(scope = AdminAccess.Scope.SUPER_ADMIN)
    @GetMapping
    public ApiResponse<Page<AdminUserResult>> list(@RequestParam(required = false) String username,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(adminUserService.list(username, AdminPagination.page(page, size)));
    }

    @AdminAccess(scope = AdminAccess.Scope.SUPER_ADMIN)
    @GetMapping("/{id}")
    public ApiResponse<AdminUserResult> detail(@PathVariable Long id) {
        return ApiResponse.ok(adminUserService.detail(id));
    }

    @AdminAccess(scope = AdminAccess.Scope.SUPER_ADMIN)
    @PostMapping
    public ApiResponse<AdminUserResult> create(@Valid @RequestBody CreateAdminUserRequest request) {
        return ApiResponse.ok(adminUserService.create(
                request.username(),
                request.password(),
                request.displayName(), request.role(), request.permissions()
        ));
    }

    @AdminAccess(scope = AdminAccess.Scope.SUPER_ADMIN)
    @PutMapping("/{id}")
    public ApiResponse<AdminUserResult> update(@PathVariable Long id,
                                               @Valid @RequestBody UpdateAdminUserRequest request,
                                               @AuthenticationPrincipal AdminPrincipal principal) {
        return ApiResponse.ok(adminUserService.update(principal.getAdminId(), id,
                request.username(), request.displayName(), request.role(), request.permissions()));
    }

    @AdminAccess(scope = AdminAccess.Scope.SUPER_ADMIN)
    @PatchMapping("/{id}/status")
    public ApiResponse<AdminUserResult> changeStatus(@PathVariable Long id,
                                                     @Valid @RequestBody ChangeAdminUserStatusRequest request,
                                                     @AuthenticationPrincipal AdminPrincipal principal) {
        Long operatorAdminId = principal == null ? null : principal.getAdminId();
        return ApiResponse.ok(adminUserService.changeStatus(operatorAdminId, id, request.status()));
    }

    @AdminAccess(scope = AdminAccess.Scope.SUPER_ADMIN)
    @PostMapping("/{id}/reset-password")
    public ApiResponse<AdminUserResult> resetPassword(@PathVariable Long id,
                                                      @Valid @RequestBody ResetAdminPasswordRequest request,
                                                      @AuthenticationPrincipal AdminPrincipal principal) {
        return ApiResponse.ok(adminUserService.resetPassword(principal.getAdminId(), id, request.newPassword()));
    }

    @AdminAccess(scope = AdminAccess.Scope.SUPER_ADMIN)
    @PostMapping("/{id}/clear-freeze")
    public ApiResponse<AdminUserResult> clearFreeze(@PathVariable Long id) {
        return ApiResponse.ok(adminUserService.clearPasswordLock(id));
    }

    @AdminAccess(scope = AdminAccess.Scope.SELF)
    @PostMapping("/me/change-password")
    public ApiResponse<Void> changeOwnPassword(@AuthenticationPrincipal AdminPrincipal principal,
                                               @Valid @RequestBody ChangeOwnPasswordRequest request) {
        adminUserService.changeOwnPassword(principal.getAdminId(), request.oldPassword(), request.newPassword());
        return ApiResponse.ok();
    }

}

package com.lianpayhub.service.admin;

import com.lianpayhub.domain.admin.AdminRole;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.admin.AdminUser;
import com.lianpayhub.domain.admin.AdminUserStatus;
import com.lianpayhub.repository.AdminUserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminUserService {

    private final AdminUserRepository adminUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final AdminPasswordPolicy passwordPolicy;

    public AdminUserService(AdminUserRepository adminUserRepository, PasswordEncoder passwordEncoder,
                            AdminPasswordPolicy passwordPolicy) {
        this.adminUserRepository = adminUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
    }

    @Transactional(readOnly = true)
    public Page<AdminUserResult> list(String username, PageRequest pageRequest) {
        Page<AdminUser> result = username == null || username.trim().isEmpty()
                ? adminUserRepository.findAll(pageRequest)
                : adminUserRepository.findByUsernameContaining(username.trim(), pageRequest);
        return result.map(AdminUserResult::new);
    }

    @Transactional(readOnly = true)
    public AdminUserResult detail(Long id) {
        return new AdminUserResult(requireAdmin(id));
    }

    @Transactional
    public AdminUserResult create(String username, String password, String displayName, AdminRole role, java.util.Set<String> permissions) {
        String normalizedUsername = normalizeUsername(username);
        if (adminUserRepository.existsByUsername(normalizedUsername)) {
            throw new BusinessException(ErrorCode.CONFLICT, "管理员用户名已存在");
        }
        passwordPolicy.validate(password);
        AdminUser adminUser = new AdminUser(
                normalizedUsername,
                passwordEncoder.encode(password),
                normalizeDisplayName(displayName, normalizedUsername)
        );
        if (role != null) adminUser.changeAccount(normalizedUsername, role);
        adminUser.changePermissions(permissions);
        return new AdminUserResult(adminUserRepository.save(adminUser));
    }

    @Transactional
    public AdminUserResult update(Long operatorId, Long id, String username, String displayName, AdminRole role, java.util.Set<String> permissions) {
        // Serialize demotions with account disabling, even if two owners edit each other.
        if (role != null && role != AdminRole.SUPER_ADMIN) {
            requireAnotherOwner(id);
        }
        AdminUser adminUser = requireAdminForUpdate(id);
        String name = username == null ? adminUser.getUsername() : normalizeUsername(username);
        AdminRole nextRole = role == null ? adminUser.getRole() : role;
        if (id.equals(operatorId) && nextRole != AdminRole.SUPER_ADMIN) {
            throw new BusinessException(ErrorCode.CONFLICT, "不能降低自己的权限，请由另一位超级管理员调整");
        }
        adminUserRepository.findByUsername(name).filter(other -> !id.equals(other.getId())).ifPresent(other -> {
            throw new BusinessException(ErrorCode.CONFLICT, "管理员用户名已存在");
        });
        boolean roleChanged = adminUser.getRole() != nextRole;
        adminUser.changeAccount(name, nextRole);
        if (roleChanged || permissions != null) adminUser.changePermissions(permissions);
        adminUser.changeDisplayName(normalizeDisplayName(displayName, adminUser.getUsername()));
        return new AdminUserResult(adminUserRepository.save(adminUser));
    }

    @Transactional
    public AdminUserResult changeStatus(Long operatorAdminId, Long id, AdminUserStatus status) {
        if (operatorAdminId != null && operatorAdminId.equals(id) && status == AdminUserStatus.DISABLED) {
            throw new BusinessException(ErrorCode.CONFLICT, "不能停用当前登录管理员");
        }
        if (status == AdminUserStatus.DISABLED) requireAnotherOwner(id);
        AdminUser adminUser = requireAdminForUpdate(id);
        adminUser.changeStatus(status);
        return new AdminUserResult(adminUserRepository.save(adminUser));
    }

    @Transactional
    public AdminUserResult clearPasswordLock(Long id) {
        AdminUser user = requireAdminForUpdate(id);
        user.clearPasswordLock();
        return new AdminUserResult(user);
    }

    @Transactional
    public AdminUserResult resetPassword(Long operatorId, Long id, String newPassword) {
        if (id.equals(operatorId)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "修改自己的密码必须提供原密码");
        }
        passwordPolicy.validate(newPassword);
        AdminUser adminUser = requireAdminForUpdate(id);
        adminUser.resetPassword(passwordEncoder.encode(newPassword));
        return new AdminUserResult(adminUserRepository.save(adminUser));
    }

    @Transactional
    public void changeOwnPassword(Long adminId, String oldPassword, String newPassword) {
        passwordPolicy.validate(newPassword);
        AdminUser adminUser = requireAdminForUpdate(adminId);
        if (!passwordEncoder.matches(oldPassword, adminUser.getPasswordHash())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "原密码不正确");
        }
        adminUser.resetPassword(passwordEncoder.encode(newPassword));
        adminUserRepository.save(adminUser);
    }

    private void requireAnotherOwner(Long id) {
        boolean anotherOwner = adminUserRepository.findByStatusOrderById(AdminUserStatus.ENABLED).stream()
                .anyMatch(user -> !id.equals(user.getId()) && user.getRole() == AdminRole.SUPER_ADMIN);
        if (!anotherOwner) {
            throw new BusinessException(ErrorCode.CONFLICT, "至少需要保留一个启用的超级管理员");
        }
    }

    private AdminUser requireAdmin(Long id) {
        return adminUserRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "管理员不存在"));
    }

    private AdminUser requireAdminForUpdate(Long id) {
        return adminUserRepository.lockById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "管理员不存在"));
    }

    private String normalizeUsername(String username) {
        String name = username == null ? "" : username.trim();
        if (name.isEmpty() || name.length() > 64) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "用户名长度应为 1 至 64 个字符");
        }
        return name;
    }

    private String normalizeDisplayName(String displayName, String fallback) {
        String value = displayName == null ? "" : displayName.trim();
        return value.isEmpty() ? fallback : value;
    }
}

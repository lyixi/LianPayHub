package com.lianpayhub.service.admin;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.config.DefaultAdminProperties;
import com.lianpayhub.domain.admin.AdminUser;
import com.lianpayhub.repository.AdminUserRepository;
import com.lianpayhub.service.security.JwtService;
import java.time.LocalDateTime;
import com.lianpayhub.web.admin.AdminProfileResult;
import com.lianpayhub.service.auth.PasswordLockPolicy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminAuthService {

    private final AdminUserRepository adminUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final DefaultAdminProperties defaultAdminProperties;

    public AdminAuthService(AdminUserRepository adminUserRepository, PasswordEncoder passwordEncoder,
                            JwtService jwtService, DefaultAdminProperties defaultAdminProperties) {
        this.adminUserRepository = adminUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.defaultAdminProperties = defaultAdminProperties;
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public AdminLoginResult login(String username, String password) {
        String normalizedUsername = username == null ? "" : username.trim();
        AdminUser adminUser = adminUserRepository.lockByUsername(normalizedUsername)
                .filter(AdminUser::isEnabled)
                .filter(user -> org.springframework.util.StringUtils.hasText(user.getPasswordHash()))
                .orElseThrow(() -> new BusinessException(ErrorCode.BAD_REQUEST, "用户名或密码错误"));
        LocalDateTime now = LocalDateTime.now();
        if (adminUser.getLockedUntil() != null && adminUser.getLockedUntil().isAfter(now)) {
            throw new BusinessException(ErrorCode.RATE_LIMITED, "登录暂时冻结，请在 " + adminUser.getLockedUntil() + " 后重试");
        }
        if (!passwordEncoder.matches(password, adminUser.getPasswordHash())) {
            adminUser.recordPasswordFailure(PasswordLockPolicy.lockUntil(adminUser.getFailedPasswordAttempts() + 1, now));
            throw new BusinessException(ErrorCode.BAD_REQUEST, "用户名或密码错误");
        }
        adminUser.markLogin();
        String token = jwtService.generateAdminToken(adminUser.getId(), adminUser.getUsername(), adminUser.getPasswordVersion());
        boolean mustChangePassword = defaultAdminProperties.isForceDefaultPasswordChange()
                && defaultAdminProperties.isInitialPassword(password);
        return new AdminLoginResult(token, adminUser.getId(), adminUser.getUsername(), adminUser.getDisplayName(),
                mustChangePassword, defaultAdminProperties.isInitialPassword(password), adminUser.getRole(), adminUser.getPermissions());
    }

    @Transactional(readOnly = true)
    public AdminProfileResult profile(Long id) {
        AdminUser user = adminUserRepository.findById(id).orElseThrow();
        return new AdminProfileResult(id, user.getUsername(), user.getDisplayName(), user.getRole(),
                defaultAdminProperties.matchesInitialHash(user.getPasswordHash(), passwordEncoder), user.getPermissions());
    }

}

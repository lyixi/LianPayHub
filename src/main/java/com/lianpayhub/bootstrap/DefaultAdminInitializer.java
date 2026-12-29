package com.lianpayhub.bootstrap;

import com.lianpayhub.domain.admin.AdminRole;
import com.lianpayhub.config.DefaultAdminProperties;
import com.lianpayhub.domain.admin.AdminUser;
import com.lianpayhub.repository.AdminUserRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class DefaultAdminInitializer implements ApplicationRunner {

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(DefaultAdminInitializer.class);

    private final DefaultAdminProperties properties;
    private final AdminUserRepository adminUserRepository;
    private final PasswordEncoder passwordEncoder;

    public DefaultAdminInitializer(DefaultAdminProperties properties, AdminUserRepository adminUserRepository,
                                   PasswordEncoder passwordEncoder) {
        this.properties = properties;
        this.adminUserRepository = adminUserRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        var accounts = adminUserRepository.findAllByOrderByIdAsc();
        if (accounts.isEmpty()) {
            AdminUser owner = new AdminUser(properties.getDefaultUsername(),
                    passwordEncoder.encode(properties.getDefaultPassword()), "默认管理员");
            owner.changeAccount(owner.getUsername(), AdminRole.SUPER_ADMIN);
            warnIfInitialPassword(adminUserRepository.save(owner));
            return;
        }
        // Development databases using ddl-auto=update have no Flyway backfill.
        boolean legacy = accounts.stream().allMatch(user -> user.getRole() == null);
        for (AdminUser account : accounts) {
            if (account.getRole() == null) {
                boolean owner = legacy && account.isEnabled();
                account.changeAccount(account.getUsername(), owner ? AdminRole.SUPER_ADMIN : AdminRole.BACKEND_ADMIN);
                if (owner) legacy = false;
            }
            if (!account.isEnabled()) continue;
            if (!org.springframework.util.StringUtils.hasText(account.getPasswordHash())) {
                String recovery = properties.recoveryPasswordFor(account.getUsername());
                if (account.getRole() == AdminRole.SUPER_ADMIN && recovery != null) {
                    account.resetPassword(passwordEncoder.encode(recovery));
                    LOG.warn("已按数据库清空标记恢复超级管理员 ID {}，请移除临时恢复配置。", account.getId());
                } else {
                    LOG.warn("管理员 ID {} 密码为空，禁止登录，等待恢复。", account.getId());
                }
                continue;
            }
            warnIfInitialPassword(account);
        }
    }

    private void warnIfInitialPassword(AdminUser account) {
        if (properties.matchesInitialHash(account.getPasswordHash(), passwordEncoder)) {
            LOG.warn("安全警告：管理员 {} 仍使用初始密码，请立即在 /console/ 的管理员页面修改密码。", account.getUsername());
        }
    }
}

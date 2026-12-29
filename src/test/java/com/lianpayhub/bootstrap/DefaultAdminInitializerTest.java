package com.lianpayhub.bootstrap;

import com.lianpayhub.config.DefaultAdminProperties;
import com.lianpayhub.domain.admin.AdminUser;
import com.lianpayhub.repository.AdminUserRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(OutputCaptureExtension.class)
class DefaultAdminInitializerTest {
    @Test
    void warnsOnEveryStartUntilActualPasswordChanges(CapturedOutput output) {
        DefaultAdminProperties properties = new DefaultAdminProperties();
        AdminUserRepository repository = mock(AdminUserRepository.class);
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
        DefaultAdminInitializer initializer = new DefaultAdminInitializer(properties, repository, encoder);
        when(repository.save(any(AdminUser.class))).thenAnswer(call -> call.getArgument(0));
        initializer.run(null);
        AdminUser existing = new AdminUser("admin", encoder.encode(properties.getDefaultPassword()), "管理员");
        when(repository.findAllByOrderByIdAsc()).thenReturn(List.of(existing));
        properties.setDefaultPassword("Different-Initial9");
        initializer.run(null);
        assertThat(output.getAll().split("安全警告：管理员 admin 仍使用初始密码", -1)).hasSize(3);
        existing.resetPassword(encoder.encode("Different-Account1"));
        initializer.run(null);
        verify(repository, times(1)).save(any(AdminUser.class));
        assertThat(output.getAll().split("安全警告：管理员 admin 仍使用初始密码", -1)).hasSize(3);
        assertThat(output.getAll()).doesNotContain(DefaultAdminProperties.BUILT_IN_PASSWORD, properties.getDefaultPassword());
    }

    @Test
    void recoveryRequiresAnExplicitClearedHashAndAnIndependentSecret() {
        var props = new DefaultAdminProperties();
        var repo = mock(AdminUserRepository.class);
        var encoder = new BCryptPasswordEncoder(4);
        var init = new DefaultAdminInitializer(props, repo, encoder);
        var owner = new AdminUser("owner", "", "Owner");
        owner.changeAccount("owner", com.lianpayhub.domain.admin.AdminRole.SUPER_ADMIN);
        when(repo.findAllByOrderByIdAsc()).thenReturn(List.of(owner));
        int version = owner.getPasswordVersion();
        init.run(null);
        assertThat(owner.getPasswordHash()).isEmpty();
        props.setRecoveryUsername("someone-else");
        props.setRecoveryPassword("Temporary-Recovery4321!");
        init.run(null);
        assertThat(owner.getPasswordHash()).isEmpty();
        props.setRecoveryUsername("owner");
        init.run(null);
        assertThat(encoder.matches("Temporary-Recovery4321!", owner.getPasswordHash())).isTrue();
        assertThat(owner.getPasswordVersion()).isEqualTo(version + 1);
        String hash = owner.getPasswordHash();
        props.setRecoveryPassword("Changed-Recovery999!");
        init.run(null);
        assertThat(owner.getPasswordHash()).isEqualTo(hash);
    }
}

package com.lianpayhub.config;

import com.lianpayhub.service.security.JwtService;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class SecurityDefaultsTest {
    @Test
    void productionUsesWarningsAndRestrictsNewPasswords() {
        new org.springframework.boot.test.context.runner.ApplicationContextRunner()
                .withPropertyValues("spring.profiles.active=prod")
                .withInitializer(new org.springframework.boot.test.context.ConfigDataApplicationContextInitializer())
                .withUserConfiguration(BoundProperties.class)
                .run(context -> {
                    DefaultAdminProperties admin = context.getBean(DefaultAdminProperties.class);
                    assertThat(admin.isForceDefaultPasswordChange()).isFalse();
                    assertThat(admin.isPasswordComplexityRequired()).isTrue();
                    assertThat(context.getEnvironment().getProperty("springdoc.api-docs.enabled")).isEqualTo("false");
                    assertThat(context.getEnvironment().getProperty("lianpayhub.security.cors-allowed-origin-patterns")).isEmpty();
                    com.lianpayhub.service.admin.AdminPasswordPolicy policy =
                            new com.lianpayhub.service.admin.AdminPasswordPolicy(admin);
                    assertThatThrownBy(() -> policy.validate("Short1!"))
                            .isInstanceOf(com.lianpayhub.common.error.BusinessException.class);
                    policy.validate("Strong-Example1");
                });
    }

    @org.springframework.boot.context.properties.EnableConfigurationProperties({DefaultAdminProperties.class, PaymentProperties.class})
    static class BoundProperties {}

    @Test
    void productionNeverRegistersSimulationProvidersEvenWithDevelopmentFlag() {
        new org.springframework.boot.test.context.runner.ApplicationContextRunner()
                .withPropertyValues("spring.profiles.active=prod", "lianpayhub.payment.dev-tools-enabled=true")
                .withUserConfiguration(BoundProperties.class,
                        com.lianpayhub.service.payment.provider.WechatPaymentProvider.class,
                        com.lianpayhub.service.payment.provider.AggregatePaymentProvider.class,
                        com.lianpayhub.service.payment.provider.OtherPaymentProvider.class)
                .run(context -> {
                    assertThat(context.getBean(PaymentProperties.class).getDevToolsEnabled()).isFalse();
                    assertThat(context.getBeansOfType(com.lianpayhub.service.payment.PaymentProvider.class)).isEmpty();
                });
    }

    @Test
    void temporaryCredentialsAreBoundToPurposeAndResource() {
        SecurityProperties props = new SecurityProperties();
        props.initializeJwtSecret();
        JwtService service = new JwtService(props);
        String receipt = service.issueOrderReceipt("17");
        String download = service.issueSyncDownload(17L, 3, java.time.Duration.ofMinutes(15));
        assertThat(service.permitsOrderStatus(receipt, "17")).isTrue();
        assertThat(service.permitsOrderStatus(receipt, "18")).isFalse();
        assertThat(service.permitsOrderStatus(download, "17")).isFalse();
        assertThat(service.permitsOrderStatus(service.generateAdminToken(17L, "test", 1), "17")).isFalse();
        assertThat(service.downloadVersion(receipt, 17L)).isNull();
        assertThat(service.downloadVersion(download, 17L)).isEqualTo(3L);
        assertThat(service.downloadVersion(download, 18L)).isNull();
        assertThat(service.downloadVersion(service.issueSyncDownload(17L, 3, java.time.Duration.ofSeconds(-1)), 17L)).isNull();
    }

    @Test
    void temporaryKeyIsRandomAndStableWithinOneInstance() {
        SecurityProperties first = new SecurityProperties();
        first.initializeJwtSecret();
        SecurityProperties second = new SecurityProperties();
        second.setJwtSecret("change-me-to-a-long-random-secret-for-production");
        second.initializeJwtSecret();
        assertThat(Base64.getDecoder().decode(first.getJwtSecret())).hasSize(32);
        assertThat(second.getJwtSecret()).isNotEqualTo(first.getJwtSecret());
        JwtService service = new JwtService(first);
        String token = service.generateAdminToken(1L, "admin", 1);
        first.initializeJwtSecret();
        assertThat(service.parse(token).getSubject()).isEqualTo("1");
        assertThatThrownBy(() -> new JwtService(second).parse(token)).isInstanceOf(io.jsonwebtoken.SignatureException.class);
    }
}

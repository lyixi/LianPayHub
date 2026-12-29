package com.lianpayhub.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.security.crypto.password.PasswordEncoder;

@Component
@ConfigurationProperties(prefix = "lianpayhub.admin")
public class DefaultAdminProperties {

    public static final String BUILT_IN_PASSWORD = "admin123456";

    private String recoveryUsername;
    private String recoveryPassword;

    public void setRecoveryUsername(String value) { recoveryUsername = value; }
    public void setRecoveryPassword(String value) { recoveryPassword = value; }

    public String recoveryPasswordFor(String username) {
        if (!username.equals(recoveryUsername) || recoveryPassword == null || isInitialPassword(recoveryPassword)
                || recoveryPassword.isBlank() || recoveryPassword.length() < 16
                || recoveryPassword.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) return null;
        return recoveryPassword;
    }

    private String defaultUsername = "admin";
    private String defaultPassword = BUILT_IN_PASSWORD;
    private boolean forceDefaultPasswordChange = false;
    private boolean passwordComplexityRequired = false;
    private boolean exportEnabled = true;

    public boolean isInitialPassword(String password) {
        return BUILT_IN_PASSWORD.equals(password)
                || defaultPassword.equals(password);
    }

    public boolean matchesInitialHash(String hash, PasswordEncoder encoder) {
        return encoder.matches(BUILT_IN_PASSWORD, hash)
                || (!BUILT_IN_PASSWORD.equals(defaultPassword) && encoder.matches(defaultPassword, hash));
    }

    public String getDefaultUsername() {
        return defaultUsername;
    }

    public void setDefaultUsername(String defaultUsername) {
        this.defaultUsername = defaultUsername;
    }

    public String getDefaultPassword() {
        return defaultPassword;
    }

    public void setDefaultPassword(String defaultPassword) {
        this.defaultPassword = defaultPassword;
    }

    public boolean isForceDefaultPasswordChange() {
        return forceDefaultPasswordChange;
    }

    public void setForceDefaultPasswordChange(boolean forceDefaultPasswordChange) {
        this.forceDefaultPasswordChange = forceDefaultPasswordChange;
    }

    public boolean isPasswordComplexityRequired() {
        return passwordComplexityRequired;
    }

    public void setPasswordComplexityRequired(boolean passwordComplexityRequired) {
        this.passwordComplexityRequired = passwordComplexityRequired;
    }

    public boolean isExportEnabled() {
        return exportEnabled;
    }

    public void setExportEnabled(boolean exportEnabled) {
        this.exportEnabled = exportEnabled;
    }
}

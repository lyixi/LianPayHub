package com.lianpayhub.service.admin;

import com.lianpayhub.domain.admin.AdminRole;

public class AdminLoginResult {

    private final AdminRole role;
    private final java.util.Set<String> permissions;
    public java.util.Set<String> getPermissions() { return permissions; }
    public AdminRole getRole() { return role; }

    private final String token;
    private final Long adminId;
    private final String username;
    private final String displayName;
    private final boolean mustChangePassword;
    private final boolean defaultPasswordWarning;

    public AdminLoginResult(String token, Long adminId, String username, String displayName,
                            boolean mustChangePassword, boolean defaultPasswordWarning, AdminRole role, java.util.Set<String> permissions) {
        this.permissions = permissions;
        this.role = role;
        this.defaultPasswordWarning = defaultPasswordWarning;
        this.token = token;
        this.adminId = adminId;
        this.username = username;
        this.displayName = displayName;
        this.mustChangePassword = mustChangePassword;
    }

    public String getToken() {
        return token;
    }

    public Long getAdminId() {
        return adminId;
    }

    public String getUsername() {
        return username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean isDefaultPasswordWarning() {
        return defaultPasswordWarning;
    }

    public boolean isMustChangePassword() {
        return mustChangePassword;
    }
}

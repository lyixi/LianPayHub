package com.lianpayhub.security;

import com.lianpayhub.domain.admin.AdminRole;
public class AdminPrincipal {

    private final Long adminId;
    private final String username;

    private final AdminRole role;
    private final java.util.Set<String> permissions;

    public AdminRole getRole() { return role; }
    public java.util.Set<String> getPermissions() { return permissions; }

    public AdminPrincipal(Long adminId, String username, AdminRole role, java.util.Set<String> permissions) {
        this.role = role;
        this.permissions = permissions;
        this.adminId = adminId;
        this.username = username;
    }

    public Long getAdminId() {
        return adminId;
    }

    public String getUsername() {
        return username;
    }
}

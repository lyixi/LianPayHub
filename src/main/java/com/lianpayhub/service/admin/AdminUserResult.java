package com.lianpayhub.service.admin;

import com.lianpayhub.domain.admin.AdminRole;
import com.lianpayhub.domain.admin.AdminUser;
import com.lianpayhub.domain.admin.AdminUserStatus;
import java.time.LocalDateTime;

public class AdminUserResult {
    private final Long id;
    private final AdminRole role;
    private final java.util.Set<String> permissions;
    public java.util.Set<String> getPermissions() { return permissions; }
    private final String username;
    private final String displayName;
    private final AdminUserStatus status;
    private final LocalDateTime lastLoginAt;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;
    private final LocalDateTime lockedUntil;
    private final int failedPasswordAttempts;

    public AdminUserResult(AdminUser adminUser) {
        this.permissions = adminUser.getPermissions();
        this.role = adminUser.getRole();
        this.id = adminUser.getId();
        this.username = adminUser.getUsername();
        this.displayName = adminUser.getDisplayName();
        this.status = adminUser.getStatus();
        this.lastLoginAt = adminUser.getLastLoginAt();
        this.createdAt = adminUser.getCreatedAt();
        this.updatedAt = adminUser.getUpdatedAt();
        this.lockedUntil = adminUser.getLockedUntil();
        this.failedPasswordAttempts = adminUser.getFailedPasswordAttempts();
    }

    public AdminRole getRole() { return role; }
    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getDisplayName() { return displayName; }
    public AdminUserStatus getStatus() { return status; }
    public LocalDateTime getLastLoginAt() { return lastLoginAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public LocalDateTime getLockedUntil() { return lockedUntil; }
    public int getFailedPasswordAttempts() { return failedPasswordAttempts; }
    public boolean isTemporarilyLocked() { return lockedUntil != null && lockedUntil.isAfter(LocalDateTime.now()); }
}

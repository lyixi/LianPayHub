package com.lianpayhub.domain.admin;

import com.lianpayhub.domain.BaseEntity;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "admin_user", indexes = {
        @Index(name = "idx_admin_user_username", columnList = "username", unique = true)
})
public class AdminUser extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 64, unique = true)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 128)
    private String passwordHash;

    @Column(name = "display_name", nullable = false, length = 128)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AdminUserStatus status = AdminUserStatus.ENABLED;

    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    @Column(name = "admin_role", length = 32)
    private AdminRole role = AdminRole.BACKEND_ADMIN;

    @Column(name = "admin_permissions", length = 2048)
    private String permissionGrants;

    public java.util.Set<String> getPermissions() { return AdminPermissions.decode(role, permissionGrants); }

    public void changePermissions(java.util.Set<String> permissions) {
        String next = AdminPermissions.encode(role, permissions);
        if (!java.util.Objects.equals(next, permissionGrants)) passwordVersion++;
        permissionGrants = next;
    }

    @Column(name = "last_login_at")
    private LocalDateTime lastLoginAt;

    @Column(name = "password_version", nullable = false)
    private Integer passwordVersion = 1;

    @Column(name = "failed_password_attempts", nullable = false)
    private int failedPasswordAttempts;

    @Column(name = "locked_until")
    private LocalDateTime lockedUntil;

    protected AdminUser() {
    }

    public AdminUser(String username, String passwordHash, String displayName) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    @com.fasterxml.jackson.annotation.JsonIgnore
    public String getPasswordHash() {
        return passwordHash;
    }

    public String getDisplayName() {
        return displayName;
    }

    public AdminUserStatus getStatus() {
        return status;
    }

    public boolean isEnabled() {
        return status == AdminUserStatus.ENABLED;
    }

    public void markLogin() {
        this.lastLoginAt = LocalDateTime.now();
        clearPasswordLock();
    }

    public LocalDateTime getLastLoginAt() {
        return lastLoginAt;
    }

    public Integer getPasswordVersion() {
        return passwordVersion;
    }

    public AdminRole getRole() { return role; }

    public void changeAccount(String username, AdminRole role) {
        if (!this.username.equals(username) || this.role != role) passwordVersion++;
        this.username = username;
        this.role = role;
    }

    public void changeDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public void changeStatus(AdminUserStatus status) {
        if (this.status != status) passwordVersion++;
        this.status = status;
    }

    public int getFailedPasswordAttempts() { return failedPasswordAttempts; }
    public LocalDateTime getLockedUntil() { return lockedUntil; }

    public void recordPasswordFailure(LocalDateTime lockUntil) {
        failedPasswordAttempts++;
        lockedUntil = lockUntil;
    }

    public void clearPasswordLock() {
        failedPasswordAttempts = 0;
        lockedUntil = null;
    }

    public void resetPassword(String passwordHash) {
        this.passwordHash = passwordHash;
        this.passwordVersion = this.passwordVersion == null ? 1 : this.passwordVersion + 1;
        clearPasswordLock();
    }
}

package com.lianpayhub.service.user;

import com.lianpayhub.domain.user.UserInfo;
import com.lianpayhub.domain.user.UserStatus;
import com.lianpayhub.domain.user.UserType;
import com.lianpayhub.service.member.MemberStatusResult;
import java.time.LocalDateTime;

public class UserProfileResult {
    private final Long id;
    private final String mobile;
    private final String username;
    private final String nickname;
    private final String avatarUrl;
    private final String avatarContentType;
    private final Long avatarSizeBytes;
    private final UserStatus status;
    private final LocalDateTime passwordSetAt;
    private final LocalDateTime lastLoginAt;
    private final boolean mustChangePassword;
    private final boolean passwordEnabled;
    private final UserType userType;
    private final LocalDateTime createdAt;
    private final String appId;
    private final String accountScope;
    private final MemberStatusResult membership;
    private final Object aiPoints;

    public UserProfileResult(UserInfo userInfo) {
        this(userInfo, null, null, null);
    }

    public UserProfileResult(UserInfo userInfo, String appId, MemberStatusResult membership, Object aiPoints) {
        this.id = userInfo.getId();
        this.mobile = userInfo.getMobile();
        this.username = userInfo.getUsername();
        this.nickname = userInfo.getNickname();
        this.avatarUrl = userInfo.getAvatarUrl();
        this.avatarContentType = userInfo.getAvatarContentType();
        this.avatarSizeBytes = userInfo.getAvatarSizeBytes();
        this.status = userInfo.getStatus();
        this.passwordSetAt = userInfo.getPasswordSetAt();
        this.lastLoginAt = userInfo.getLastLoginAt();
        this.mustChangePassword = userInfo.isMustChangePassword();
        this.passwordEnabled = userInfo.getPasswordHash() != null && !userInfo.getPasswordHash().isEmpty();
        this.userType = userInfo.getUserType();
        this.createdAt = userInfo.getCreatedAt();
        this.appId = appId;
        this.accountScope = userInfo.getAccountScope().startsWith("app:") ? "APP" : "GLOBAL";
        this.membership = membership;
        this.aiPoints = aiPoints;
    }

    public Long getId() { return id; }
    public String getMobile() { return mobile; }
    public String getUsername() { return username; }
    public String getNickname() { return nickname; }
    public String getAvatarUrl() { return avatarUrl; }
    public String getAvatarContentType() { return avatarContentType; }
    public Long getAvatarSizeBytes() { return avatarSizeBytes; }
    public UserStatus getStatus() { return status; }
    public LocalDateTime getPasswordSetAt() { return passwordSetAt; }
    public LocalDateTime getLastLoginAt() { return lastLoginAt; }
    public boolean isMustChangePassword() { return mustChangePassword; }
    public boolean isPasswordEnabled() { return passwordEnabled; }
    public UserType getUserType() { return userType; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public String getAppId() { return appId; }
    public String getAccountScope() { return accountScope; }
    public MemberStatusResult getMembership() { return membership; }
    public Object getAiPoints() { return aiPoints; }
}

package com.lianpayhub.service.member;

import com.lianpayhub.domain.member.MemberStatus;
import java.time.LocalDateTime;

public class MemberStatusResult {
    private final boolean active;
    private final MemberStatus status;
    private final LocalDateTime expireAt;
    private final String membershipType;
    private final Integer membershipLevel;
    private final String scope;

    public MemberStatusResult(boolean active, MemberStatus status, LocalDateTime expireAt) {
        this(active, status, expireAt, null, null, null);
    }

    public MemberStatusResult(boolean active, MemberStatus status, LocalDateTime expireAt,
                              String membershipType, Integer membershipLevel, String scope) {
        this.active = active;
        this.status = status;
        this.expireAt = expireAt;
        this.membershipType = membershipType;
        this.membershipLevel = membershipLevel;
        this.scope = scope;
    }

    public static MemberStatusResult inactive() {
        return new MemberStatusResult(false, null, null);
    }

    public boolean isActive() { return active; }
    public MemberStatus getStatus() { return status; }
    public LocalDateTime getExpireAt() { return expireAt; }
    public boolean isPermanent() { return com.lianpayhub.domain.member.MemberInfo.PERMANENT_EXPIRY.equals(expireAt); }
    public String getMembershipType() { return membershipType; }
    public Integer getMembershipLevel() { return membershipLevel; }
    public String getScope() { return scope; }
}

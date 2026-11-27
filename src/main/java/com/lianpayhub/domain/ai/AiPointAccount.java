package com.lianpayhub.domain.ai;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.BaseEntity;
import javax.persistence.*;

@Entity
@Table(name = "ai_point_account", indexes = {
        @Index(name = "uk_ai_point_account_user_app", columnList = "user_id,app_id", unique = true)
})
public class AiPointAccount extends BaseEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id", nullable = false)
    private Long userId;
    @Column(name = "app_id", nullable = false, length = 64)
    private String appId;
    @Column(name = "balance_points", nullable = false)
    private long balancePoints;

    protected AiPointAccount() {}
    public AiPointAccount(Long userId, String appId) { this.userId = userId; this.appId = appId; }
    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getAppId() { return appId; }
    public long getBalancePoints() { return balancePoints; }

    public void debit(long points) {
        if (points <= 0 || balancePoints < points) throw new BusinessException(ErrorCode.AI_POINTS_INSUFFICIENT);
        balancePoints -= points;
    }

    public void settleActualUsage(long points) {
        if (points <= 0 || balancePoints < Long.MIN_VALUE + points)
            throw new BusinessException(ErrorCode.SERVER_ERROR, "AI 点数结算值无效");
        balancePoints -= points;
    }

    public void credit(long points) {
        if (points <= 0 || Long.MAX_VALUE - balancePoints < points) throw new BusinessException(ErrorCode.BAD_REQUEST, "点数变更值无效");
        balancePoints += points;
    }
}

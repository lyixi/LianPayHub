package com.lianpayhub.domain.ai;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.BaseEntity;
import java.math.BigDecimal;
import jakarta.persistence.*;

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
    @Column(name = "balance_points", nullable = false, precision = 24, scale = 6)
    private BigDecimal balancePoints = AiPointAmount.ZERO;

    protected AiPointAccount() {}
    public AiPointAccount(Long userId, String appId) { this.userId = userId; this.appId = appId; }
    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getAppId() { return appId; }
    public BigDecimal getBalancePoints() { return balancePoints; }

    public void debit(BigDecimal points) {
        points = AiPointAmount.require(points);
        if (points.signum() <= 0 || balancePoints.compareTo(points) < 0)
            throw new BusinessException(ErrorCode.AI_POINTS_INSUFFICIENT);
        balancePoints = balancePoints.subtract(points);
    }

    public void settleActualUsage(BigDecimal points) {
        points = AiPointAmount.require(points);
        if (points.signum() <= 0)
            throw new BusinessException(ErrorCode.SERVER_ERROR, "AI 点数结算值无效");
        balancePoints = AiPointAmount.require(balancePoints.subtract(points));
    }

    public void credit(BigDecimal points) {
        points = AiPointAmount.require(points);
        if (points.signum() <= 0) throw new BusinessException(ErrorCode.BAD_REQUEST, "点数变更值无效");
        balancePoints = AiPointAmount.require(balancePoints.add(points));
    }

    public void credit(long points) { credit(BigDecimal.valueOf(points)); }
}

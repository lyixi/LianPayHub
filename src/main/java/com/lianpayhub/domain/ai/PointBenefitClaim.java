package com.lianpayhub.domain.ai;

import java.math.BigDecimal;
import java.time.LocalDate;
import jakarta.persistence.*;

@Entity
@Table(name = "ai_point_benefit_claim", uniqueConstraints = @UniqueConstraint(
        name = "uk_ai_point_benefit_claim", columnNames = {"user_id", "wallet_id", "period_type", "period_start"}))
public class PointBenefitClaim {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id", nullable = false)
    private Long userId;
    @Column(name = "wallet_id", length = 64, nullable = false)
    private String walletId;
    @Column(name = "period_type", length = 8, nullable = false)
    private String periodType;
    @Column(name = "period_start", nullable = false)
    private LocalDate periodStart;
    @Column(precision = 18, scale = 6, nullable = false)
    private BigDecimal points;

    protected PointBenefitClaim() {}

    public PointBenefitClaim(Long userId, String walletId, String periodType, LocalDate periodStart, BigDecimal points) {
        this.userId = userId;
        this.walletId = walletId;
        this.periodType = periodType;
        this.periodStart = periodStart;
        this.points = points;
    }

    public BigDecimal getPoints() { return points; }
}

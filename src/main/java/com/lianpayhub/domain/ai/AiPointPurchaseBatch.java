package com.lianpayhub.domain.ai;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "ai_point_purchase_batch",
        uniqueConstraints = @UniqueConstraint(name = "uk_point_batch_order", columnNames = "order_id"),
        indexes = @Index(name = "idx_point_purchase_batch_wallet", columnList = "user_id,wallet_id,expires_at,id"))
public class AiPointPurchaseBatch {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "order_id")
    private Long orderId;
    @Column(name = "benefit_type", length = 8)
    private String benefitType;
    @Column(name = "benefit_name", length = 128)
    private String benefitName;
    @Column(name = "user_id", nullable = false)
    private Long userId;
    @Column(name = "wallet_id", nullable = false, length = 64)
    private String walletId;
    @Column(name = "granted_points", nullable = false, precision = 24, scale = 6)
    private BigDecimal grantedPoints;
    @Column(name = "remaining_points", nullable = false, precision = 24, scale = 6)
    private BigDecimal remainingPoints;
    @Column(name = "expires_at")
    private LocalDateTime expiresAt;
}

package com.lianpayhub.domain.ai;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import javax.persistence.*;

@Entity
@Table(name = "ai_point_purchase_batch", indexes = @Index(name = "idx_point_purchase_batch_wallet",
        columnList = "user_id,wallet_id,expires_at,order_id"))
public class AiPointPurchaseBatch {
    @Id
    @Column(name = "order_id")
    private Long orderId;
    @Column(name = "user_id", nullable = false)
    private Long userId;
    @Column(name = "wallet_id", nullable = false, length = 64)
    private String walletId;
    @Column(name = "granted_points", nullable = false, precision = 24, scale = 6)
    private BigDecimal grantedPoints;
    @Column(name = "remaining_points", nullable = false, precision = 24, scale = 6)
    private BigDecimal remainingPoints;
    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;
}

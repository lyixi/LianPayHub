package com.lianpayhub.domain.purchase;

import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "purchase_session", indexes = @Index(name = "idx_purchase_session_expiry", columnList = "expires_at"))
public class PurchaseSessionRecord {
    @Id
    @Column(name = "token_hash", columnDefinition = "CHAR(64)")
    private String tokenHash;
    @Column(name = "app_id", length = 64, nullable = false)
    private String appId;
    @Column(name = "user_id", nullable = false)
    private Long userId;
    @Column(name = "token_version")
    private Long tokenVersion;
    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;
}

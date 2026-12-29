package com.lianpayhub.domain.auth;

import java.time.LocalDateTime;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

@Entity
@Table(name = "sms_rate_limit", indexes = @Index(name = "idx_sms_rate_limit_expire", columnList = "expire_at"))
public class SmsRateLimit {
    @Id
    @Column(name = "rate_key", length = 128, nullable = false)
    private String rateKey;

    @Column(name = "request_count", nullable = false)
    private int requestCount;

    @Column(name = "expire_at", nullable = false)
    private LocalDateTime expireAt;
}

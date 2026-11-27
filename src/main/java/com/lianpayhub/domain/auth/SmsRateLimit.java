package com.lianpayhub.domain.auth;

import java.time.LocalDateTime;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Table;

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

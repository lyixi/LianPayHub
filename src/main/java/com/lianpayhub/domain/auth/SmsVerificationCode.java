package com.lianpayhub.domain.auth;

import java.time.LocalDateTime;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

@Entity
@Table(name = "sms_verification_code", indexes = @Index(name = "idx_sms_verification_expire", columnList = "expire_at"))
public class SmsVerificationCode {
    @Id
    @Column(name = "code_key", length = 128, nullable = false)
    private String codeKey;

    @Column(name = "code_hash", length = 128, nullable = false)
    private String codeHash;

    @Column(name = "nonce", length = 36, nullable = false)
    private String nonce;

    @Column(name = "expire_at", nullable = false)
    private LocalDateTime expireAt;

    @Column(name = "last_sent_at", nullable = false)
    private LocalDateTime lastSentAt;

    @Column(name = "attempts", nullable = false)
    private int attempts;
}

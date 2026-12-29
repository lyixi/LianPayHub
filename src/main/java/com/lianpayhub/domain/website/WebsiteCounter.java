package com.lianpayhub.domain.website;

import jakarta.persistence.*;

/** Permanent totals and short-lived deduplication buckets. Atomic updates use JDBC. */
@Entity
@Table(name="website_counter", indexes=@Index(name="idx_counter_expiry",columnList="expires_ms"))
public class WebsiteCounter {
    @Id @Column(name="counter_key",length=160) private String key;
    @Column(nullable=false) private long hits;
    @Column(name="expires_ms") private Long expiresMs;
}

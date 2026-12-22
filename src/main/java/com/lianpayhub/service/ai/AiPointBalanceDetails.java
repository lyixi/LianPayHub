package com.lianpayhub.service.ai;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class AiPointBalanceDetails {
    public final BigDecimal balancePoints;
    public final LocalDateTime asOf;
    public final List<Group> groups;

    public AiPointBalanceDetails(BigDecimal balancePoints, LocalDateTime asOf, List<Group> groups) {
        this.balancePoints = balancePoints;
        this.asOf = asOf;
        this.groups = groups;
    }

    public enum Status { PERMANENT, ACTIVE, USED, EXPIRED }

    public static final class Group {
        public final Status status;
        public final String source;
        public final String name;
        public final LocalDate expiryDate;
        public final BigDecimal totalPoints;
        public final BigDecimal remainingPoints;
        public final LocalDateTime expiresAt;

        public Group(Status status, String source, String name, BigDecimal totalPoints, BigDecimal remainingPoints,
                     LocalDateTime expiresAt) {
            this.status = status;
            this.source = source;
            this.name = name;
            this.expiryDate = expiresAt == null ? null : expiresAt.toLocalDate();
            this.totalPoints = totalPoints;
            this.remainingPoints = remainingPoints;
            this.expiresAt = expiresAt;
        }
    }
}

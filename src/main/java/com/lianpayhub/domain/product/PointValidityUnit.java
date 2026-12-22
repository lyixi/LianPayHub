package com.lianpayhub.domain.product;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

public enum PointValidityUnit {
    PRODUCT(null), APP(null), PERMANENT(null),
    YEAR(ChronoUnit.YEARS), MONTH(ChronoUnit.MONTHS), WEEK(ChronoUnit.WEEKS),
    DAY(ChronoUnit.DAYS), HOUR(ChronoUnit.HOURS);

    private final ChronoUnit duration;

    PointValidityUnit(ChronoUnit duration) {
        this.duration = duration;
    }

    public boolean hasAmount() { return duration != null; }

    public LocalDateTime expiresAt(LocalDateTime start, Integer amount) {
        if (this == PERMANENT) return null;
        return start.plus(amount, duration);
    }
}

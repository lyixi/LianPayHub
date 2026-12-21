package com.lianpayhub.service.auth;

import java.time.LocalDateTime;

public final class PasswordLockPolicy {
    private static final int ATTEMPTS_PER_LOCK = 5;

    private PasswordLockPolicy() {}

    public static LocalDateTime lockUntil(int failures, LocalDateTime now) {
        if (failures % ATTEMPTS_PER_LOCK != 0) return null;
        int step = Math.min(4, failures / ATTEMPTS_PER_LOCK - 1);
        return now.plusMinutes(15L << step);
    }
}

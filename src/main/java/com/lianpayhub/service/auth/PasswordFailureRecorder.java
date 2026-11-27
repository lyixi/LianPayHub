package com.lianpayhub.service.auth;

import java.time.LocalDateTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PasswordFailureRecorder {
    private final JdbcTemplate jdbc;

    public PasswordFailureRecorder(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(Long userId, int maxAttempts, int lockMinutes) {
        jdbc.update("UPDATE user_info SET "
                        + "token_version = token_version + CASE WHEN failed_password_attempts + 1 >= ? THEN 1 ELSE 0 END, "
                        + "locked_until = CASE WHEN failed_password_attempts + 1 >= ? THEN ? ELSE locked_until END, "
                        + "failed_password_attempts = failed_password_attempts + 1 WHERE id = ?",
                maxAttempts, maxAttempts, LocalDateTime.now().plusMinutes(lockMinutes), userId);
    }
}

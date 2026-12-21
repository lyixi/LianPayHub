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
    public void record(Long userId, Long tokenVersion) {
        LocalDateTime now = LocalDateTime.now();
        jdbc.query("select failed_password_attempts from user_info where id=? and token_version=? and status='ENABLED' "
                        + "and (locked_until is null or locked_until<=?) for update",
                (row, index) -> row.getInt(1), userId, tokenVersion, now).stream().findFirst().ifPresent(previous -> {
                    int failures = previous + 1;
                    LocalDateTime lockUntil = PasswordLockPolicy.lockUntil(failures, now);
                    jdbc.update("update user_info set failed_password_attempts=?, locked_until=?, "
                            + "token_version=token_version+? where id=?", failures, lockUntil, lockUntil == null ? 0 : 1, userId);
                });
    }
}

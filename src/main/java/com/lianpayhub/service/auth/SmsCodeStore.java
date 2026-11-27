package com.lianpayhub.service.auth;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import java.time.Instant;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class SmsCodeStore {
    private static final LocalDateTime EPOCH = LocalDateTime.ofInstant(Instant.EPOCH, ZoneOffset.UTC);

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate independentTransaction;

    public SmsCodeStore(JdbcTemplate jdbc, PasswordEncoder passwordEncoder, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.independentTransaction = new TransactionTemplate(transactionManager);
        this.independentTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public String reserve(String appId, String mobile, String code, int expireMinutes, int cooldownSeconds) {
        String key = key(appId, mobile);
        String hash = passwordEncoder.encode(code);
        String nonce = UUID.randomUUID().toString();
        LocalDateTime now = LocalDateTime.now();
        boolean reserved = Boolean.TRUE.equals(independentTransaction.execute(status -> {
            jdbc.update("INSERT IGNORE INTO sms_verification_code "
                            + "(code_key, code_hash, nonce, expire_at, last_sent_at, attempts) VALUES (?, '', '', ?, ?, 0)",
                    key, EPOCH, EPOCH);
            List<CodeRow> rows = jdbc.query("SELECT code_hash, expire_at, last_sent_at, attempts FROM sms_verification_code "
                            + "WHERE code_key = ? FOR UPDATE", (rs, index) -> new CodeRow(
                    rs.getString(1), rs.getTimestamp(2).toLocalDateTime(), rs.getTimestamp(3).toLocalDateTime(),
                    rs.getInt(4)), key);
            if (rows.isEmpty()) return false;
            CodeRow row = rows.get(0);
            if (row.lastSentAt.plusSeconds(cooldownSeconds).isAfter(now)) return false;
            jdbc.update("UPDATE sms_verification_code SET code_hash = ?, nonce = ?, expire_at = ?, "
                            + "last_sent_at = ?, attempts = 0 WHERE code_key = ?",
                    hash, nonce, now.plusMinutes(expireMinutes), now, key);
            return true;
        }));
        if (!reserved) {
            throw new BusinessException(ErrorCode.RATE_LIMITED, "验证码发送过于频繁，请稍后再试");
        }
        return nonce;
    }

    public void requireWithinLimit(String key, int maxRequests, Duration duration) {
        boolean allowed = Boolean.TRUE.equals(independentTransaction.execute(status -> {
            jdbc.update("INSERT IGNORE INTO sms_rate_limit (rate_key, request_count, expire_at) VALUES (?, 0, ?)",
                    key, EPOCH);
            List<RateRow> rows = jdbc.query("SELECT request_count, expire_at FROM sms_rate_limit "
                    + "WHERE rate_key = ? FOR UPDATE", (rs, index) -> new RateRow(
                    rs.getInt(1), rs.getTimestamp(2).toLocalDateTime()), key);
            if (rows.isEmpty()) return false;
            LocalDateTime now = LocalDateTime.now();
            RateRow row = rows.get(0);
            if (!row.expireAt.isAfter(now)) {
                jdbc.update("UPDATE sms_rate_limit SET request_count = 1, expire_at = ? WHERE rate_key = ?",
                        now.plus(duration), key);
                return true;
            }
            if (row.count >= maxRequests) return false;
            jdbc.update("UPDATE sms_rate_limit SET request_count = request_count + 1 WHERE rate_key = ?", key);
            return true;
        }));
        if (!allowed) throw new BusinessException(ErrorCode.RATE_LIMITED);
    }

    public void removeIfCurrent(String appId, String mobile, String nonce) {
        jdbc.update("DELETE FROM sms_verification_code WHERE code_key = ? AND nonce = ?", key(appId, mobile), nonce);
    }

    public void verifyAndConsume(String appId, String mobile, String code, int maxAttempts) {
        String key = key(appId, mobile);
        Verification result = independentTransaction.execute(status -> {
            Verification checked = checkLocked(key, code, maxAttempts);
            if (checked == Verification.OK) invalidate(key);
            return checked;
        });
        requireSuccess(result);
    }

    public void verifyPairAndConsume(String appId, String oldMobile, String oldCode,
                                     String newMobile, String newCode, int maxAttempts) {
        String oldKey = key(appId, oldMobile);
        String newKey = key(appId, newMobile);
        Verification result = independentTransaction.execute(status -> {
            boolean oldFirst = oldKey.compareTo(newKey) < 0;
            Verification first = checkLocked(oldFirst ? oldKey : newKey,
                    oldFirst ? oldCode : newCode, maxAttempts);
            if (first != Verification.OK) return first;
            Verification second = checkLocked(oldFirst ? newKey : oldKey,
                    oldFirst ? newCode : oldCode, maxAttempts);
            if (second != Verification.OK) return second;
            invalidate(oldKey);
            invalidate(newKey);
            return Verification.OK;
        });
        requireSuccess(result);
    }

    private Verification checkLocked(String key, String code, int maxAttempts) {
        List<CodeRow> rows = jdbc.query("SELECT code_hash, expire_at, last_sent_at, attempts FROM sms_verification_code "
                        + "WHERE code_key = ? FOR UPDATE", (rs, index) -> new CodeRow(
                rs.getString(1), rs.getTimestamp(2).toLocalDateTime(), rs.getTimestamp(3).toLocalDateTime(),
                rs.getInt(4)), key);
        if (rows.isEmpty()) return Verification.EXPIRED;
        CodeRow row = rows.get(0);
        if (!row.expireAt.isAfter(LocalDateTime.now())) return Verification.EXPIRED;
        if (row.attempts >= maxAttempts) {
            invalidate(key);
            return Verification.LIMITED;
        }
        if (passwordEncoder.matches(code.trim(), row.hash)) return Verification.OK;
        if (row.attempts + 1 >= maxAttempts) {
            invalidate(key);
        } else {
            jdbc.update("UPDATE sms_verification_code SET attempts = attempts + 1 WHERE code_key = ?", key);
        }
        return Verification.INVALID;
    }

    private void requireSuccess(Verification result) {
        if (result == Verification.OK) return;
        if (result == Verification.EXPIRED) throw new BusinessException(ErrorCode.BAD_REQUEST, "验证码不存在或已过期");
        if (result == Verification.LIMITED) throw new BusinessException(ErrorCode.RATE_LIMITED, "验证码错误次数过多，请重新获取");
        throw new BusinessException(ErrorCode.BAD_REQUEST, "验证码不正确");
    }

    @Scheduled(cron = "0 17 3 * * *")
    public void deleteExpiredRows() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(1);
        jdbc.update("DELETE FROM sms_verification_code WHERE expire_at < ? AND last_sent_at < ?", cutoff, cutoff);
        jdbc.update("DELETE FROM sms_rate_limit WHERE expire_at < ?", cutoff);
    }

    private String key(String appId, String mobile) {
        return appId.trim() + ":" + mobile.trim();
    }

    private void invalidate(String key) {
        jdbc.update("UPDATE sms_verification_code SET code_hash = '', expire_at = ?, attempts = 0 WHERE code_key = ?",
                EPOCH, key);
    }

    private enum Verification { OK, EXPIRED, LIMITED, INVALID }

    private static class CodeRow {
        private final String hash;
        private final LocalDateTime expireAt;
        private final LocalDateTime lastSentAt;
        private final int attempts;

        private CodeRow(String hash, LocalDateTime expireAt, LocalDateTime lastSentAt, int attempts) {
            this.hash = hash;
            this.expireAt = expireAt;
            this.lastSentAt = lastSentAt;
            this.attempts = attempts;
        }
    }

    private static class RateRow {
        private final int count;
        private final LocalDateTime expireAt;

        private RateRow(int count, LocalDateTime expireAt) {
            this.count = count;
            this.expireAt = expireAt;
        }
    }
}

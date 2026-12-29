package com.lianpayhub.service.website;

import com.lianpayhub.config.SecurityProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WebsiteCounterService {
    private final JdbcTemplate jdbc;
    private final SecurityProperties security;

    public WebsiteCounterService(JdbcTemplate jdbc, SecurityProperties security) {
        this.jdbc = jdbc;
        this.security = security;
    }

    @Transactional
    public void count(String target, String visitor, String ip) {
        long now = System.currentTimeMillis();
        String network = bucket(target, "ip", ip);
        String browser = bucket(target, "visitor", visitor);
        // Always lock in this order. Reject rotating visitor ids before allocating new rows.
        if (lockBucket(network, now, Duration.ofHours(1)) >= 20) return;
        if (lockBucket(browser, now, Duration.ofHours(24)) > 0) return;
        jdbc.update("UPDATE website_counter SET hits=hits+1 WHERE counter_key IN (?,?)", network, browser);
        jdbc.update("INSERT INTO website_counter(counter_key,hits) VALUES (?,1) ON DUPLICATE KEY UPDATE hits=hits+1",
                "total:" + target);
        jdbc.update("""
                INSERT INTO website_counter(counter_key,hits,expires_ms) VALUES (?,1,?)
                ON DUPLICATE KEY UPDATE hits=hits+1
                """, WebsiteTrafficService.hourKey(java.time.Instant.ofEpochMilli(now)) + target,
                now + Duration.ofDays(32).toMillis());
    }

    private long lockBucket(String key, long now, Duration duration) {
        jdbc.update("""
                INSERT INTO website_counter(counter_key,hits,expires_ms) VALUES (?,0,?)
                ON DUPLICATE KEY UPDATE hits=IF(expires_ms<=?,0,hits),
                    expires_ms=IF(expires_ms<=?,?,expires_ms)
                """, key, now + duration.toMillis(), now, now, now + duration.toMillis());
        return jdbc.queryForObject("SELECT hits FROM website_counter WHERE counter_key=? FOR UPDATE", Long.class, key);
    }

    private String bucket(String target, String kind, String value) {
        try {
            String input = security.getJwtSecret() + ":website:" + target + ":" + kind + ":" + value;
            return kind + ":" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    public Map<String,Long> totals(String kind) {
        String prefix = "total:" + kind + ":";
        Map<String,Long> result = new HashMap<>();
        jdbc.query("SELECT counter_key,hits FROM website_counter WHERE counter_key LIKE ?", rs -> {
            result.put(rs.getString(1).substring(prefix.length()), rs.getLong(2));
        }, prefix + "%");
        return result;
    }

    @Scheduled(fixedDelay=600000, initialDelay=600000)
    public void cleanup() {
        jdbc.update("DELETE FROM website_counter WHERE expires_ms<=? LIMIT 10000", System.currentTimeMillis());
    }
}

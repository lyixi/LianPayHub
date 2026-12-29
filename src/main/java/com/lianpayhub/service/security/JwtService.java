package com.lianpayhub.service.security;

import com.lianpayhub.config.SecurityProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.util.Date;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    private final SecurityProperties securityProperties;
    private final SecretKey signingKey;

    public JwtService(SecurityProperties securityProperties) {
        this.securityProperties = securityProperties;
        this.signingKey = new SecretKeySpec(Base64.getDecoder().decode(securityProperties.getJwtSecret()), "HmacSHA256");
    }

    public String generateAdminToken(Long adminId, String username) {
        return generateAdminToken(adminId, username, null);
    }

    public String generateAdminToken(Long adminId, String username, Integer passwordVersion) {
        Date now = new Date();
        Date expireAt = new Date(now.getTime() + securityProperties.getJwtExpireMinutes() * 60L * 1000L);
        return Jwts.builder()
                .subject(String.valueOf(adminId))
                .claim("username", username)
                .claim("passwordVersion", passwordVersion)
                .claim("type", "ADMIN")
                .issuedAt(now)
                .expiration(expireAt)
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    public String generateUserToken(Long userId, String appId, String mobile, String deviceCode,
                                    Long tokenVersion, Integer expireMinutes) {
        Date now = new Date();
        int safeExpireMinutes = expireMinutes == null || expireMinutes < 1 ? securityProperties.getJwtExpireMinutes() : expireMinutes;
        Date expireAt = new Date(now.getTime() + safeExpireMinutes * 60L * 1000L);
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("appId", appId)
                .claim("mobile", mobile)
                .claim("deviceCode", deviceCode)
                .claim("tokenVersion", tokenVersion)
                .claim("type", "USER")
                .issuedAt(now)
                .expiration(expireAt)
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    public String generateUserToken(Long userId, String appId, String mobile, Long tokenVersion) {
        return generateUserToken(userId, appId, mobile, null, tokenVersion, securityProperties.getJwtExpireMinutes());
    }

    public String issueSyncDownload(Long fileId, long version, java.time.Duration ttl) {
        Date now = new Date();
        return Jwts.builder().subject(fileId.toString()).claim("type", "SYNC_DOWNLOAD")
                .claim("version", version).issuedAt(now).expiration(new Date(now.getTime() + ttl.toMillis()))
                .signWith(signingKey, Jwts.SIG.HS256).compact();
    }

    public Long downloadVersion(String token, Long fileId) {
        if (token == null || fileId == null) return null;
        try {
            Claims claims = parse(token);
            Object version = claims.get("version");
            if ("SYNC_DOWNLOAD".equals(claims.get("type")) && fileId.toString().equals(claims.getSubject())
                    && claims.getExpiration() != null && version instanceof Number) {
                return ((Number) version).longValue();
            }
        } catch (io.jsonwebtoken.JwtException | IllegalArgumentException ignored) {
            // Invalid and expired links have the same public response.
        }
        return null;
    }

    public String issueOrderReceipt(String orderNo) {
        Date now = new Date();
        return Jwts.builder().subject(orderNo).claim("type", "ORDER_RECEIPT")
                .issuedAt(now).expiration(new Date(now.getTime() + 1800000L))
                .signWith(signingKey, Jwts.SIG.HS256).compact();
    }

    public boolean permitsOrderStatus(String token, String orderNo) {
        if (token == null || orderNo == null) return false;
        try {
            Claims claims = parse(token);
            return "ORDER_RECEIPT".equals(claims.get("type")) && orderNo.equals(claims.getSubject())
                    && claims.getExpiration() != null;
        } catch (io.jsonwebtoken.JwtException | IllegalArgumentException ex) {
            return false;
        }
    }

    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}

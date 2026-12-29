package com.lianpayhub.service.security;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.app.AppInfo;
import com.lianpayhub.domain.app.AppType;
import com.lianpayhub.domain.user.BindingStatus;
import com.lianpayhub.domain.user.UserInfo;
import com.lianpayhub.repository.UserAppBindingRepository;
import com.lianpayhub.repository.UserInfoRepository;
import com.lianpayhub.service.app.AppService;
import java.time.LocalDateTime;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class PurchaseSessionService {
    private final JdbcTemplate jdbc;
    private final AppService apps;
    private final UserInfoRepository users;
    private final UserAppBindingRepository bindings;

    public PurchaseSessionService(JdbcTemplate jdbc, AppService apps, UserInfoRepository users,
                                  UserAppBindingRepository bindings) {
        this.jdbc = jdbc;
        this.apps = apps;
        this.users = users;
        this.bindings = bindings;
    }

    public AppInfo accountApp(String appId, Long userId) {
        AppInfo app = apps.requireEnabledApp(appId);
        if (app.getAppType() == AppType.DEVICE_ONLY || userId == null || !users.findById(userId).filter(user -> user.isEnabled() && !user.isTemporarilyLocked()).isPresent()
                || !bindings.findByUserIdAndAppId(userId, appId).filter(binding -> binding.getStatus() == BindingStatus.ENABLED).isPresent())
            throw denied();
        return app;
    }

    public Session session(String token) {
        if (token == null || !token.matches("[a-f0-9]{64}")) throw expiredSession();
        Session session = jdbc.query("SELECT app_id,user_id,token_version FROM purchase_session WHERE token_hash=? AND expires_at>?",
                (rs, row) -> new Session(rs.getString(1), rs.getLong(2), (Long) rs.getObject(3)), hash(token), LocalDateTime.now())
                .stream().findFirst().orElseThrow(this::expiredSession);
        accountApp(session.appId, session.userId);
        UserInfo user = users.findById(session.userId).orElseThrow(this::denied);
        if (!Objects.equals(user.getTokenVersion(), session.version)) throw expiredSession();
        return session;
    }

    public String hash(String token) {
        try {
            byte[] bytes = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            StringBuilder result = new StringBuilder(64);
            for (byte value : bytes) result.append(String.format("%02x", value & 255));
            return result.toString();
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private BusinessException expiredSession() {
        return new BusinessException(ErrorCode.PURCHASE_SESSION_EXPIRED);
    }

    private BusinessException denied() {
        return new BusinessException(ErrorCode.FORBIDDEN, "购买会话无效，请从 APP 重新打开");
    }

    public static final class Session {
        public final String appId;
        public final Long userId;
        final Long version;
        public Session(String appId, Long userId, Long version) {
            this.appId = appId;
            this.userId = userId;
            this.version = version;
        }
    }
}

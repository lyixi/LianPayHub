package com.lianpayhub.service.ai;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.PointBenefitClaim;
import com.lianpayhub.domain.ai.PointBenefitDefaults;
import com.lianpayhub.domain.ai.PointBenefits;
import com.lianpayhub.domain.app.AppInfo;
import com.lianpayhub.repository.PointBenefitClaimRepository;
import com.lianpayhub.repository.PointBenefitDefaultsRepository;
import com.lianpayhub.service.app.AppService;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PointBenefitService {
    private static final int GLOBAL_DEFAULTS = 1;
    private static final ZoneId PERIOD_ZONE = ZoneId.of("Asia/Shanghai");
    private static final LocalDate WELCOME_ONCE = LocalDate.of(1970, 1, 1);
    private final AppService apps;
    private final AiPointService points;
    private final PointBenefitDefaultsRepository defaults;
    private final PointBenefitClaimRepository claims;
    private final JdbcTemplate jdbc;

    public PointBenefitService(AppService apps, AiPointService points, PointBenefitDefaultsRepository defaults,
                               PointBenefitClaimRepository claims, JdbcTemplate jdbc) {
        this.apps = apps;
        this.points = points;
        this.defaults = defaults;
        this.claims = claims;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public PointBenefits sharedDefaults() {
        return defaults.findById(GLOBAL_DEFAULTS).map(PointBenefitDefaults::getBenefits).orElseGet(PointBenefits::new);
    }

    @Transactional
    public PointBenefits saveSharedDefaults(PointBenefits benefits) {
        defaults.save(new PointBenefitDefaults(GLOBAL_DEFAULTS, benefits));
        return benefits;
    }

    @Transactional
    public void welcome(AppInfo app, Long userId, boolean newAccount, boolean firstAppLogin) {
        if (!newAccount && !(app.isIndependentPointWallet() && firstAppLogin)) return;
        BigDecimal amount = base(app).welcome;
        if (amount == null || amount.signum() == 0) return;

        lockUser(userId);
        String wallet = points.walletId(app.getAppId());
        if (!existing(userId, wallet, "WELCOME", WELCOME_ONCE).isPresent())
            grant(userId, app.getAppId(), wallet, "WELCOME", WELCOME_ONCE, amount);
    }

    @Transactional(readOnly = true)
    public List<PeriodStatus> status(Long userId, String appId) {
        AppInfo app = apps.requireEnabledApp(appId);
        String wallet = points.walletId(appId);
        PointBenefits base = base(app);
        PointBenefits overrides = activeOverrides(userId, app);
        LocalDate today = LocalDate.now(PERIOD_ZONE);
        List<PeriodStatus> result = new ArrayList<>();
        for (Period period : Period.values()) result.add(status(userId, wallet, period, today, base, overrides));
        return result;
    }

    @Transactional
    public PeriodStatus claim(Long userId, String appId, Period period) {
        lockUser(userId);
        AppInfo app = apps.requireEnabledApp(appId);
        String wallet = points.walletId(appId);
        LocalDate today = LocalDate.now(PERIOD_ZONE);
        PeriodStatus status = status(userId, wallet, period, today, base(app), activeOverrides(userId, app));
        if (!status.claimable) return status;

        grant(userId, appId, wallet, period.name(), status.periodStart, status.points);
        return new PeriodStatus(period, status.periodStart, status.points, status.points);
    }

    private void lockUser(Long userId) {
        if (jdbc.queryForList("SELECT id FROM user_info WHERE id=? FOR UPDATE", Long.class, userId).isEmpty())
            throw new BusinessException(ErrorCode.FORBIDDEN, "账号不可用");
    }

    private Optional<PointBenefitClaim> existing(Long userId, String wallet, String period, LocalDate start) {
        return claims.findByUserIdAndWalletIdAndPeriodTypeAndPeriodStart(userId, wallet, period, start);
    }

    private void grant(Long userId, String appId, String wallet, String period, LocalDate start, BigDecimal amount) {
        claims.save(new PointBenefitClaim(userId, wallet, period, start, amount));
        points.grant(userId, appId, amount, null, "POINT_BENEFIT_" + period);
    }

    private static boolean usesAppBenefits(AppInfo app) {
        return app.isSingleAppAccount() || app.isIndependentPointWallet();
    }

    private PointBenefits base(AppInfo app) {
        if (!usesAppBenefits(app)) return sharedDefaults();
        return app.getPointBenefits() == null ? new PointBenefits() : app.getPointBenefits();
    }

    private PointBenefits activeOverrides(Long userId, AppInfo app) {
        String query = "SELECT MAX(p.point_daily), MAX(p.point_weekly), MAX(p.point_monthly) "
                + "FROM member_info m JOIN payment_order o ON o.id=m.order_id AND o.user_id=m.user_id "
                + "JOIN product_info p ON p.id=o.shop_product_id AND p.app_id=o.app_id "
                + "JOIN app_info a ON a.app_id=o.app_id "
                + "WHERE m.user_id=? AND m.member_subject_type='USER' AND m.status='ACTIVE' "
                + "AND m.start_at<=? AND m.expire_at>? AND o.pay_status IN ('PAID','PARTIAL_REFUNDED') "
                + "AND p.product_type IN ('VIP','PERMANENT_ACCESS') ";
        LocalDateTime now = LocalDateTime.now();
        List<Object> args = new ArrayList<>();
        args.add(userId);
        args.add(now);
        args.add(now);
        if (usesAppBenefits(app)) {
            query += "AND o.app_id=?";
            args.add(app.getAppId());
        } else {
            query += "AND a.single_app_account=FALSE AND a.independent_point_wallet=FALSE";
        }
        return jdbc.queryForObject(query, (row, index) -> new PointBenefits(null, row.getBigDecimal(1),
                row.getBigDecimal(2), row.getBigDecimal(3)), args.toArray());
    }

    private PeriodStatus status(Long userId, String wallet, Period period, LocalDate today,
                                PointBenefits base, PointBenefits overrides) {
        LocalDate start = period.start(today);
        BigDecimal configured = period.amount(overrides);
        if (configured == null) configured = period.amount(base);
        BigDecimal claimed = existing(userId, wallet, period.name(), start).map(PointBenefitClaim::getPoints).orElse(null);
        return new PeriodStatus(period, start, configured == null ? BigDecimal.ZERO : configured, claimed);
    }

    public enum Period {
        DAILY, WEEKLY, MONTHLY;

        public static Period parse(String value) {
            try {
                return valueOf(value.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "领取周期必须是 daily、weekly 或 monthly");
            }
        }

        private LocalDate start(LocalDate today) {
            switch (this) {
                case DAILY: return today;
                case WEEKLY: return today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                default: return today.withDayOfMonth(1);
            }
        }

        private LocalDate next(LocalDate start) {
            switch (this) {
                case DAILY: return start.plusDays(1);
                case WEEKLY: return start.plusWeeks(1);
                default: return start.plusMonths(1);
            }
        }

        private BigDecimal amount(PointBenefits benefits) {
            switch (this) {
                case DAILY: return benefits.daily;
                case WEEKLY: return benefits.weekly;
                default: return benefits.monthly;
            }
        }
    }

    public static class PeriodStatus {
        public final String period;
        public final LocalDate periodStart;
        public final OffsetDateTime nextAt;
        public final BigDecimal points;
        public final BigDecimal claimedPoints;
        public final boolean claimable;

        private PeriodStatus(Period period, LocalDate periodStart, BigDecimal points, BigDecimal claimedPoints) {
            this.period = period.name().toLowerCase(Locale.ROOT);
            this.periodStart = periodStart;
            this.nextAt = period.next(periodStart).atStartOfDay(PERIOD_ZONE).toOffsetDateTime();
            this.points = points;
            this.claimedPoints = claimedPoints;
            this.claimable = points.signum() > 0 && claimedPoints == null;
        }
    }
}

package com.lianpayhub.service.ai;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.PointBenefitClaim;
import com.lianpayhub.domain.ai.PointBenefitDefaults;
import com.lianpayhub.domain.ai.PointBenefits;
import com.lianpayhub.domain.app.AppInfo;
import com.lianpayhub.domain.product.ProductInfo;
import com.lianpayhub.repository.PointBenefitClaimRepository;
import com.lianpayhub.repository.PointBenefitDefaultsRepository;
import com.lianpayhub.repository.ProductInfoRepository;
import com.lianpayhub.service.app.AppService;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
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
    private final ProductInfoRepository products;

    public PointBenefitService(AppService apps, AiPointService points, PointBenefitDefaultsRepository defaults,
                               PointBenefitClaimRepository claims, JdbcTemplate jdbc, ProductInfoRepository products) {
        this.apps = apps;
        this.points = points;
        this.defaults = defaults;
        this.claims = claims;
        this.jdbc = jdbc;
        this.products = products;
    }

    @Transactional(readOnly = true)
    public PointBenefits sharedDefaults() {
        return defaults.findById(GLOBAL_DEFAULTS).map(PointBenefitDefaults::getBenefits).orElseGet(PointBenefits::new);
    }

    @Transactional
    public PointBenefits saveSharedDefaults(PointBenefits benefits) {
        if (benefits.terms == null) benefits.terms = sharedDefaults().terms;
        defaults.save(new PointBenefitDefaults(GLOBAL_DEFAULTS, benefits));
        return benefits;
    }

    @Transactional
    public void welcome(AppInfo app, Long userId, boolean newAccount, boolean firstAppLogin) {
        if (!newAccount && !(app.isIndependentPointWallet() && firstAppLogin)) return;
        PointBenefits global = sharedDefaults();
        PointBenefits local = appBenefits(app);
        Policy policy = new Policy("welcome", global.welcome);
        policy.apply(global.term("welcome"));
        policy.apply(local.term("welcome"));
        policy.overrideAmount(local.welcome);
        if (policy.points.signum() == 0) return;

        lockUser(userId);
        String wallet = points.walletId(app.getAppId());
        if (!existing(userId, wallet, "WELCOME", WELCOME_ONCE).isPresent())
            grant(userId, app.getAppId(), wallet, "WELCOME", WELCOME_ONCE, policy);
    }

    @Transactional(readOnly = true)
    public List<PeriodStatus> status(Long userId, String appId) {
        AppInfo app = apps.requireEnabledApp(appId);
        String wallet = points.walletId(appId);
        PointBenefits global = sharedDefaults();
        PointBenefits local = appBenefits(app);
        List<ProductInfo> memberships = activeMembershipProducts(userId, app);
        LocalDate today = LocalDate.now(PERIOD_ZONE);
        List<PeriodStatus> result = new ArrayList<>();
        for (Period period : Period.values()) {
            result.add(status(userId, wallet, period, today, policy(period, global, local, memberships)));
        }
        return result;
    }

    @Transactional
    public PeriodStatus claim(Long userId, String appId, Period period) {
        lockUser(userId);
        AppInfo app = apps.requireEnabledApp(appId);
        String wallet = points.walletId(appId);
        LocalDate today = LocalDate.now(PERIOD_ZONE);
        Policy policy = policy(period, sharedDefaults(), appBenefits(app), activeMembershipProducts(userId, app));
        PeriodStatus status = status(userId, wallet, period, today, policy);
        if (!status.claimable) return status;

        grant(userId, appId, wallet, period.name(), status.periodStart, policy);
        return new PeriodStatus(period, status.periodStart, policy, policy.points);
    }

    private void lockUser(Long userId) {
        if (jdbc.queryForList("SELECT id FROM user_info WHERE id=? FOR UPDATE", Long.class, userId).isEmpty())
            throw new BusinessException(ErrorCode.FORBIDDEN, "账号不可用");
    }

    private Optional<PointBenefitClaim> existing(Long userId, String wallet, String period, LocalDate start) {
        return claims.findByUserIdAndWalletIdAndPeriodTypeAndPeriodStart(userId, wallet, period, start);
    }

    private void grant(Long userId, String appId, String wallet, String period, LocalDate start, Policy policy) {
        claims.save(new PointBenefitClaim(userId, wallet, period, start, policy.points));
        points.grantBenefitPoints(userId, appId, wallet, policy.points, period, policy.name,
                policy.validity.expiresAt(LocalDateTime.now()));
    }

    private PointBenefits appBenefits(AppInfo app) {
        return app.getPointBenefits() == null ? new PointBenefits() : app.getPointBenefits();
    }

    private List<ProductInfo> activeMembershipProducts(Long userId, AppInfo app) {
        String query = "SELECT DISTINCT p.id "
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
        if (app.isSingleAppAccount() || app.isIndependentPointWallet()) {
            query += "AND o.app_id=?";
            args.add(app.getAppId());
        } else {
            query += "AND a.single_app_account=FALSE AND a.independent_point_wallet=FALSE";
        }
        List<Long> ids = jdbc.queryForList(query, Long.class, args.toArray());
        List<ProductInfo> result = ids.isEmpty() ? new ArrayList<>() : products.findAllById(ids);
        result.sort(Comparator.comparing(ProductInfo::getId));
        return result;
    }

    private Policy policy(Period period, PointBenefits global, PointBenefits local, List<ProductInfo> memberships) {
        String type = period.name().toLowerCase(Locale.ROOT);
        Policy policy = new Policy(type, period.amount(global));
        policy.apply(global.term(type));
        policy.overrideAmount(period.amount(local));
        policy.apply(local.term(type));

        BigDecimal selectedAmount = null;
        PointBenefits.Term selectedTerm = null;
        for (ProductInfo product : memberships) {
            PointBenefits benefits = product.getPointBenefits();
            BigDecimal amount = period.amount(benefits);
            PointBenefits.Term term = benefits.term(type);
            if (amount != null && (selectedAmount == null || amount.compareTo(selectedAmount) > 0)) {
                selectedAmount = amount;
                selectedTerm = term;
            } else if (amount == null && selectedAmount == null && selectedTerm == null && term != null
                    && (term.validityAmount != null || (term.name != null && !term.name.trim().isEmpty()))) {
                selectedTerm = term;
            }
        }
        policy.overrideAmount(selectedAmount);
        policy.apply(selectedTerm);
        return policy;
    }

    private PeriodStatus status(Long userId, String wallet, Period period, LocalDate today, Policy policy) {
        LocalDate start = period.start(today);
        BigDecimal claimed = existing(userId, wallet, period.name(), start).map(PointBenefitClaim::getPoints).orElse(null);
        return new PeriodStatus(period, start, policy, claimed);
    }

    private static class Policy {
        private BigDecimal points = BigDecimal.ZERO;
        private String name;
        private PointBenefits.Term validity = new PointBenefits.Term();

        private Policy(String type, BigDecimal amount) {
            name = PointBenefits.defaultName(type);
            validity.validityUnit = "welcome".equals(type) ? PointBenefits.Unit.YEAR : PointBenefits.Unit.MONTH;
            validity.validityAmount = 1;
            overrideAmount(amount);
        }

        private void overrideAmount(BigDecimal amount) {
            if (amount != null) points = amount;
        }

        private void apply(PointBenefits.Term term) {
            if (term == null) return;
            if (term.name != null && !term.name.trim().isEmpty()) name = term.name.trim();
            if (term.validityAmount != null && term.validityUnit != null) validity = term;
        }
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
        public final String name;
        public final PointBenefits.Unit validityUnit;
        public final int validityAmount;
        public final boolean claimable;

        private PeriodStatus(Period period, LocalDate periodStart, Policy policy, BigDecimal claimedPoints) {
            this.period = period.name().toLowerCase(Locale.ROOT);
            this.periodStart = periodStart;
            this.nextAt = period.next(periodStart).atStartOfDay(PERIOD_ZONE).toOffsetDateTime();
            this.points = policy.points;
            this.name = policy.name;
            this.validityUnit = policy.validity.validityUnit;
            this.validityAmount = policy.validity.validityAmount;
            this.claimedPoints = claimedPoints;
            this.claimable = points.signum() > 0 && claimedPoints == null;
        }
    }
}

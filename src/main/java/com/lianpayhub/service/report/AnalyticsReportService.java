package com.lianpayhub.service.report;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnalyticsReportService {

    private static final DateTimeFormatter MONTH_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM");

    private final JdbcTemplate jdbc;

    public AnalyticsReportService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public AnalyticsResult analytics(AnalyticsGranularity granularity, AnalyticsMetric metric,
                                     String appId, int periods) {
        return analytics(granularity, metric, appId, periods, LocalDate.now());
    }

    AnalyticsResult analytics(AnalyticsGranularity granularity, AnalyticsMetric metric,
                              String appId, int periods, LocalDate today) {
        AnalyticsGranularity safeGranularity = granularity == null ? AnalyticsGranularity.DAY : granularity;
        AnalyticsMetric safeMetric = metric == null ? AnalyticsMetric.ORDER_COUNT : metric;
        int safePeriods = safePeriods(safeGranularity, periods);
        String safeAppId = normalizeAppId(appId);
        LocalDate cursor = firstPeriodStart(safeGranularity, safePeriods, today);
        long[] values = loadPeriods(safeGranularity, safeMetric, safeAppId, cursor, safePeriods);
        List<AnalyticsPoint> points = new ArrayList<>(safePeriods);
        long totalValue = 0L;
        long totalAmountCents = 0L;
        boolean monetary = safeMetric == AnalyticsMetric.PAID_AMOUNT || safeMetric == AnalyticsMetric.REFUND_AMOUNT;

        for (long value : values) {
            long amountCents = monetary ? value : 0;
            points.add(new AnalyticsPoint(formatPeriod(safeGranularity, cursor), value, amountCents));
            totalValue += value;
            totalAmountCents += amountCents;
            cursor = nextPeriod(safeGranularity, cursor);
        }

        return new AnalyticsResult(safeGranularity, safeMetric, safeAppId, points, totalValue, totalAmountCents);
    }

    private int safePeriods(AnalyticsGranularity granularity, int periods) {
        int max = granularity == AnalyticsGranularity.DAY ? 90 : 36;
        if (granularity == AnalyticsGranularity.YEAR) {
            max = 10;
        }
        return Math.min(Math.max(periods, 1), max);
    }

    private LocalDate firstPeriodStart(AnalyticsGranularity granularity, int periods, LocalDate today) {
        if (granularity == AnalyticsGranularity.MONTH) {
            return YearMonth.from(today).minusMonths(periods - 1L).atDay(1);
        }
        if (granularity == AnalyticsGranularity.YEAR) {
            return LocalDate.of(today.getYear() - periods + 1, 1, 1);
        }
        return today.minusDays(periods - 1L);
    }

    private LocalDate nextPeriod(AnalyticsGranularity granularity, LocalDate start) {
        if (granularity == AnalyticsGranularity.MONTH) {
            return start.plusMonths(1);
        }
        if (granularity == AnalyticsGranularity.YEAR) {
            return start.plusYears(1);
        }
        return start.plusDays(1);
    }

    private String formatPeriod(AnalyticsGranularity granularity, LocalDate start) {
        if (granularity == AnalyticsGranularity.MONTH) {
            return MONTH_FORMATTER.format(start);
        }
        if (granularity == AnalyticsGranularity.YEAR) {
            return String.valueOf(start.getYear());
        }
        return start.toString();
    }

    private long[] loadPeriods(AnalyticsGranularity granularity, AnalyticsMetric metric,
                               String appId, LocalDate start, int periods) {
        if (granularity == AnalyticsGranularity.DAY && metric == AnalyticsMetric.LAUNCH_COUNT
                && appId == null && periods > 1 && isMySql57()) {
            return loadGlobalLaunchDays(start, periods);
        }
        String table;
        String timeColumn = "created_at";
        String predicate = "";
        String aggregate = "COUNT(*)";
        switch (metric) {
            case ORDER_COUNT:
                table = "payment_order";
                break;
            case PAID_AMOUNT:
            case PAID_ORDER_COUNT:
                table = "payment_order";
                timeColumn = "paid_at";
                predicate = " AND pay_status='PAID'";
                if (metric == AnalyticsMetric.PAID_AMOUNT) aggregate = "COALESCE(SUM(amount_cents),0)";
                break;
            case LAUNCH_COUNT:
                table = "launch_record";
                break;
            case LOGIN_COUNT:
                table = "app_login_log";
                break;
            case REFUND_AMOUNT:
            case REFUND_COUNT:
                table = "payment_refund";
                timeColumn = "processed_at";
                predicate = " AND status='SUCCESS'";
                if (metric == AnalyticsMetric.REFUND_AMOUNT) aggregate = "COALESCE(SUM(amount_cents),0)";
                break;
            case ADAPTER_REPORT_COUNT:
                table = "adapter_report";
                break;
            case NEW_USER_COUNT:
                table = "user_info";
                break;
            case NEW_DEVICE_COUNT:
                table = "device_info";
                break;
            default:
                throw new IllegalArgumentException("Unsupported analytics metric " + metric);
        }

        // Keep an independently optimizable range predicate for each bucket and send the whole
        // report in one round trip. BETWEEN intentionally includes both adjacent midnights.
        boolean scoped = appId != null && metric != AnalyticsMetric.NEW_USER_COUNT;
        String bucket = "(SELECT " + aggregate + " FROM " + table
                + " WHERE " + timeColumn + " BETWEEN ? AND ?" + predicate + (scoped ? " AND app_id=?" : "") + ")";
        String sql = "SELECT " + String.join(", ", Collections.nCopies(periods, bucket));
        List<Object> parameters = new ArrayList<>(periods * (scoped ? 3 : 2));
        for (int i = 0; i < periods; i++) {
            LocalDate end = nextPeriod(granularity, start);
            parameters.add(start.atStartOfDay());
            parameters.add(end.atStartOfDay());
            if (scoped) parameters.add(appId);
            start = end;
        }
        return jdbc.queryForObject(sql, (row, rowNum) -> {
            long[] values = new long[periods];
            for (int i = 0; i < periods; i++) {
                values[i] = row.getLong(i + 1);
            }
            return values;
        }, parameters.toArray());
    }

    private boolean isMySql57() {
        return Boolean.TRUE.equals(jdbc.execute((ConnectionCallback<Boolean>) connection -> {
            java.sql.DatabaseMetaData metadata = connection.getMetaData();
            return "MySQL".equals(metadata.getDatabaseProductName())
                    && metadata.getDatabaseMajorVersion() == 5 && metadata.getDatabaseMinorVersion() == 7;
        }));
    }

    private long[] loadGlobalLaunchDays(LocalDate start, int periods) {
        // MySQL 5.7 scans the (app_id, created_at) index for every unscoped bucket.
        String sql = "SELECT DATE(created_at), COUNT(*), SUM(TIME_TO_SEC(TIME(created_at))=0)"
                + " FROM launch_record FORCE INDEX (idx_launch_record_app_time)"
                + " WHERE created_at BETWEEN ? AND ? GROUP BY DATE(created_at)";
        long startDay = start.toEpochDay();
        return jdbc.query(sql, rows -> {
            long[] values = new long[periods];
            while (rows.next()) {
                int day = (int) (rows.getObject(1, LocalDate.class).toEpochDay() - startDay);
                if (day < periods) values[day] += rows.getLong(2);
                // Each midnight also belongs to the preceding inclusive reporting bucket.
                if (day > 0) values[day - 1] += rows.getLong(3);
            }
            return values;
        }, start.atStartOfDay(), start.plusDays(periods).atStartOfDay());
    }

    private String normalizeAppId(String appId) {
        if (appId == null || appId.trim().isEmpty()) {
            return null;
        }
        return appId.trim();
    }
}

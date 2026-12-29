package com.lianpayhub;

import com.lianpayhub.domain.launch.LaunchEventType;
import com.lianpayhub.repository.LaunchRecordRepository;
import com.lianpayhub.service.report.AnalyticsGranularity;
import com.lianpayhub.service.report.AnalyticsMetric;
import com.lianpayhub.service.report.AnalyticsResult;
import com.lianpayhub.service.report.AnalyticsReportService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;

@MySqlIntegrationTest
@SpringBootTest
class AnalyticsReportIntegrationTest {
    @Autowired AnalyticsReportService analytics;
    @Autowired LaunchRecordRepository launches;
    @Autowired JdbcTemplate jdbc;

    @Test
    @Transactional
    void scopedAndGlobalBucketsRetainInclusiveMidnights() {
        LocalDate today = LocalDate.now();
        for (AnalyticsGranularity granularity : AnalyticsGranularity.values()) {
            LocalDate current = granularity == AnalyticsGranularity.DAY ? today
                    : granularity == AnalyticsGranularity.MONTH ? today.withDayOfMonth(1) : today.withDayOfYear(1);
            LocalDate first = shift(granularity, current, -2);
            LocalDate end = shift(granularity, current, 1);
            insert("report-a", first.atStartOfDay());
            insert("report-a", current.atStartOfDay());
            insert("report-a", current.atStartOfDay().plusSeconds(1));
            insert("report-a", end.atStartOfDay());
            insert("report-b", current.atStartOfDay());
            insert("report-b", end.atStartOfDay().plusSeconds(1));
            for (String app : new String[] {null, "report-a", "report-missing"}) {
                AnalyticsResult result = analytics.analytics(granularity, AnalyticsMetric.LAUNCH_COUNT, app, 3);
                long total = 0;
                LocalDate start = first;
                for (int i = 0; i < 3; i++) {
                    LocalDate next = shift(granularity, start, 1);
                    long expected = app == null ? launches.countByCreatedAtBetween(start.atStartOfDay(), next.atStartOfDay())
                            : launches.countByAppIdAndCreatedAtBetween(app, start.atStartOfDay(), next.atStartOfDay());
                    assertEquals(expected, result.getPoints().get(i).getValue());
                    assertEquals(0, result.getPoints().get(i).getAmountCents());
                    total += expected;
                    start = next;
                }
                assertEquals(total, result.getTotalValue());
            }
        }
    }

    private void insert(String app, LocalDateTime time) {
        jdbc.update("INSERT INTO launch_record(app_id,event_type,created_at) VALUES (?, ?, ?)",
                app, LaunchEventType.LAUNCH.name(), time);
    }

    private LocalDate shift(AnalyticsGranularity granularity, LocalDate date, int periods) {
        switch (granularity) {
            case YEAR: return date.plusYears(periods);
            case MONTH: return date.plusMonths(periods);
            default: return date.plusDays(periods);
        }
    }
}

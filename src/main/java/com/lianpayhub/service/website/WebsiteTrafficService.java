package com.lianpayhub.service.website;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WebsiteTrafficService {
    public enum Period { TODAY, YESTERDAY, WEEK, MONTH }
    public record Point(String label, long views, long clicks) {}
    public record Rank(String target, long hits) {}
    public record Report(List<Point> points, Map<String,List<Rank>> rankings, String updated, String started) {}

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("yyyyMMddHH");
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private final JdbcTemplate jdbc;

    public WebsiteTrafficService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void markStart() {
        jdbc.update("""
                INSERT INTO website_counter(counter_key,hits) VALUES ('traffic:start',?)
                ON DUPLICATE KEY UPDATE hits=hits
                """, System.currentTimeMillis());
    }

    static String hourKey(Instant instant) {
        return "hour:" + HOUR.format(instant.atZone(ZONE)) + ":";
    }

    @Transactional(readOnly=true)
    public Report report(Period period) {
        return reportAt(period, LocalDateTime.now(ZONE));
    }

    Report reportAt(Period period, LocalDateTime now) {
        LocalDateTime today = now.toLocalDate().atStartOfDay();
        LocalDateTime start = today.minusDays(switch (period) {
            case TODAY -> 0;
            case YESTERDAY -> 1;
            case WEEK -> 6;
            case MONTH -> 29;
        });
        LocalDateTime end = period == Period.YESTERDAY ? today : now.truncatedTo(ChronoUnit.HOURS).plusHours(1);
        boolean hourly = period == Period.TODAY || period == Period.YESTERDAY;
        DateTimeFormatter labels = DateTimeFormatter.ofPattern(hourly ? "HH:00" : "MM/dd");
        Map<String,long[]> series = new LinkedHashMap<>();
        for (var t=start; t.isBefore(end); t=t.plusHours(hourly ? 1 : 24)) {
            series.put(labels.format(t), new long[2]);
        }
        Map<String,Map<String,Long>> totals = new HashMap<>();
        // The fixed-width timestamp prefix keeps the range scan on the primary key.
        jdbc.query("""
                SELECT counter_key, hits FROM website_counter
                WHERE counter_key >= ? AND counter_key < ?
                """, rs -> {
            String key = rs.getString(1);
            String target = key.substring(16);
            int separator = target.indexOf(':');
            if (separator < 1) return;
            String kind = target.substring(0, separator);
            long hits = rs.getLong(2);
            String label = labels.format(LocalDateTime.parse(key.substring(5,15), HOUR));
            series.get(label)["ACTION".equals(kind) ? 1 : 0] += hits;
            totals.computeIfAbsent(kind, ignored -> new HashMap<>()).merge(target,hits,Long::sum);
        }, hourKey(start.atZone(ZONE).toInstant()), hourKey(end.atZone(ZONE).toInstant()));
        var points = series.entrySet().stream()
                .map(e -> new Point(e.getKey(),e.getValue()[0],e.getValue()[1])).toList();
        Map<String,List<Rank>> rankings = new HashMap<>();
        totals.forEach((kind,items) -> rankings.put(kind,items.entrySet().stream()
                .map(e -> new Rank(e.getKey(),e.getValue()))
                .sorted(Comparator.comparingLong(Rank::hits).reversed().thenComparing(Rank::target))
                .limit(10).toList()));
        long since = jdbc.queryForObject("SELECT hits FROM website_counter WHERE counter_key='traffic:start'",Long.class);
        return new Report(points,rankings,STAMP.format(now),STAMP.format(Instant.ofEpochMilli(since).atZone(ZONE)));
    }
}

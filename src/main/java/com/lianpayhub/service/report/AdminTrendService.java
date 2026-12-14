package com.lianpayhub.service.report;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminTrendService {
    private final AnalyticsReportService analytics;

    public AdminTrendService(AnalyticsReportService analytics) {
        this.analytics = analytics;
    }

    @Transactional(readOnly = true)
    public List<DailyTrendItem> dailyTrend(int days, String appId) {
        LocalDate today = LocalDate.now();
        List<AnalyticsPoint> orders = points(AnalyticsMetric.ORDER_COUNT, days, appId, today);
        List<AnalyticsPoint> paidOrders = points(AnalyticsMetric.PAID_ORDER_COUNT, days, appId, today);
        List<AnalyticsPoint> paidAmounts = points(AnalyticsMetric.PAID_AMOUNT, days, appId, today);
        List<AnalyticsPoint> logins = points(AnalyticsMetric.LOGIN_COUNT, days, appId, today);
        List<AnalyticsPoint> launches = points(AnalyticsMetric.LAUNCH_COUNT, days, appId, today);
        List<DailyTrendItem> result = new ArrayList<>(orders.size());
        for (int i = 0; i < orders.size(); i++) {
            result.add(new DailyTrendItem(orders.get(i).getPeriod(), orders.get(i).getValue(),
                    paidOrders.get(i).getValue(), paidAmounts.get(i).getAmountCents(),
                    logins.get(i).getValue(), launches.get(i).getValue()));
        }
        return result;
    }

    private List<AnalyticsPoint> points(AnalyticsMetric metric, int days, String appId, LocalDate today) {
        return analytics.analytics(AnalyticsGranularity.DAY, metric, appId, days, today).getPoints();
    }
}

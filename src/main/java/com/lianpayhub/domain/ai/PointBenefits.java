package com.lianpayhub.domain.ai;

import java.math.BigDecimal;
import javax.persistence.Column;
import javax.persistence.Embeddable;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Digits;

@Embeddable
public class PointBenefits {
    @DecimalMin("0") @Digits(integer = 12, fraction = 6)
    @Column(name = "point_welcome", precision = 18, scale = 6)
    public BigDecimal welcome;

    @DecimalMin("0") @Digits(integer = 12, fraction = 6)
    @Column(name = "point_daily", precision = 18, scale = 6)
    public BigDecimal daily;

    @DecimalMin("0") @Digits(integer = 12, fraction = 6)
    @Column(name = "point_weekly", precision = 18, scale = 6)
    public BigDecimal weekly;

    @DecimalMin("0") @Digits(integer = 12, fraction = 6)
    @Column(name = "point_monthly", precision = 18, scale = 6)
    public BigDecimal monthly;

    public PointBenefits() {}

    public BigDecimal getWelcome() { return welcome; }
    public BigDecimal getDaily() { return daily; }
    public BigDecimal getWeekly() { return weekly; }
    public BigDecimal getMonthly() { return monthly; }

    public PointBenefits(BigDecimal welcome, BigDecimal daily, BigDecimal weekly, BigDecimal monthly) {
        this.welcome = welcome;
        this.daily = daily;
        this.weekly = weekly;
        this.monthly = monthly;
    }
}

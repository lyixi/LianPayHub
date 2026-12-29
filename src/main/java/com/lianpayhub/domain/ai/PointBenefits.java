package com.lianpayhub.domain.ai;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Embeddable;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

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

    @Convert(converter = PointBenefitTermsConverter.class)
    @Column(name = "point_terms", length = 4096)
    @Valid
    public Terms terms;

    public Term term(String type) {
        if (terms == null) return null;
        switch (type) {
            case "welcome": return terms.welcome;
            case "daily": return terms.daily;
            case "weekly": return terms.weekly;
            case "monthly": return terms.monthly;
            default: return null;
        }
    }

    public static class Terms {
        @Valid public Term welcome;
        @Valid public Term daily;
        @Valid public Term weekly;
        @Valid public Term monthly;

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Terms)) return false;
            Terms terms = (Terms) other;
            return Objects.equals(welcome, terms.welcome) && Objects.equals(daily, terms.daily)
                    && Objects.equals(weekly, terms.weekly) && Objects.equals(monthly, terms.monthly);
        }

        @Override
        public int hashCode() { return Objects.hash(welcome, daily, weekly, monthly); }
    }

    public static String defaultName(String type) {
        switch (type) {
            case "welcome": return "新用户赠点";
            case "daily": return "每日领取点数";
            case "weekly": return "每周领取点数";
            case "monthly": return "每月领取点数";
            default: return "权益赠点";
        }
    }

    public static class Term {
        @Size(max = 128)
        public String name;
        @Min(1) @Max(3650)
        public Integer validityAmount;
        public Unit validityUnit;

        @JsonIgnore
        @AssertTrue(message = "有效期数值和单位需同时设置")
        public boolean isValidityComplete() {
            return (validityAmount == null) == (validityUnit == null);
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Term)) return false;
            Term term = (Term) other;
            return Objects.equals(name, term.name) && Objects.equals(validityAmount, term.validityAmount)
                    && validityUnit == term.validityUnit;
        }

        @Override
        public int hashCode() { return Objects.hash(name, validityAmount, validityUnit); }

        public LocalDateTime expiresAt(LocalDateTime grantedAt) {
            switch (validityUnit) {
                case DAY: return grantedAt.plusDays(validityAmount);
                case YEAR: return grantedAt.plusYears(validityAmount);
                default: return grantedAt.plusMonths(validityAmount);
            }
        }
    }

    public enum Unit { DAY, MONTH, YEAR }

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

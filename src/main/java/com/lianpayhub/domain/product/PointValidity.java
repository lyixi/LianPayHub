package com.lianpayhub.domain.product;

import java.time.DateTimeException;
import java.time.LocalDateTime;

public final class PointValidity {
    public final PointValidityUnit unit;
    public final Integer amount;

    private PointValidity(PointValidityUnit unit, Integer amount) {
        this.unit = unit;
        this.amount = amount;
    }

    public static boolean valid(PointValidityUnit unit, Integer amount, boolean plan) {
        if (unit == null) return amount == null;
        if (unit == PointValidityUnit.PRODUCT && !plan) return false;
        if (!unit.hasAmount()) return amount == null;
        if (amount == null || amount <= 0) return false;
        try {
            return unit.expiresAt(LocalDateTime.now(), amount).getYear() <= 9999;
        } catch (DateTimeException | ArithmeticException ex) {
            return false;
        }
    }

    public static PointValidity resolve(ProductPlan plan, ProductInfo product, int appDays) {
        PointValidityUnit unit = plan.getPointValidityUnit();
        Integer amount = plan.getPointValidityAmount();
        if (unit == null || unit == PointValidityUnit.PRODUCT) {
            unit = product.getPointValidityUnit();
            amount = product.getPointValidityAmount();
        }
        if (unit == null || unit == PointValidityUnit.APP) return new PointValidity(PointValidityUnit.DAY, appDays);
        return new PointValidity(unit, amount);
    }
}

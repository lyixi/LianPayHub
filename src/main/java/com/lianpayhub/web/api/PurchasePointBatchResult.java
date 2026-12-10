package com.lianpayhub.web.api;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class PurchasePointBatchResult {
    public final String orderNo;
    public final BigDecimal grantedPoints;
    public final BigDecimal remainingPoints;
    public final LocalDateTime expiresAt;
    public final boolean expired;

    public PurchasePointBatchResult(String orderNo, BigDecimal grantedPoints, BigDecimal remainingPoints,
                                    LocalDateTime expiresAt, boolean expired) {
        this.orderNo = orderNo;
        this.grantedPoints = grantedPoints;
        this.remainingPoints = remainingPoints;
        this.expiresAt = expiresAt;
        this.expired = expired;
    }
}

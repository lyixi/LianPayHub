package com.lianpayhub.domain.log;

public enum PaymentEventType {
    ORDER_CREATED,
    ORDER_CLOSED,
    MANUAL_PAYMENT_REPORTED,
    PAYMENT_SUCCESS,
    PAYMENT_FAILED,
    REFUND_CREATED,
    REFUND_SUCCESS,
    REFUND_FAILED
}

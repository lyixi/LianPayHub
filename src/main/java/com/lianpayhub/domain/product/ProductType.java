package com.lianpayhub.domain.product;

public enum ProductType {
    VIP,
    AI_CREDITS,
    FEATURE,
    OTHER,
    PERMANENT_ACCESS,
    METERED_RECHARGE;

    public boolean isMembership() {
        return this == VIP || this == PERMANENT_ACCESS;
    }

    public FulfillmentType fulfillment() {
        switch (this) {
            case VIP: return FulfillmentType.MEMBERSHIP_DURATION;
            case PERMANENT_ACCESS: return FulfillmentType.PERMANENT_MEMBERSHIP;
            case AI_CREDITS: return FulfillmentType.CREDIT_GRANT;
            default: return FulfillmentType.MANUAL;
        }
    }
}

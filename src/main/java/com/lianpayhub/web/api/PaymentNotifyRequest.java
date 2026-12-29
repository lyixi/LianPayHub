package com.lianpayhub.web.api;

import jakarta.validation.constraints.NotBlank;

public class PaymentNotifyRequest {
    @NotBlank
    private String payload;

    public String payload() {
        return payload;
    }
}

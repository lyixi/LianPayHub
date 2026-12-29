package com.lianpayhub.web.admin;

import jakarta.validation.constraints.NotBlank;

public class AdminMarkPaidRequest {
    @NotBlank
    private String tradeNo;

    public String tradeNo() {
        return tradeNo;
    }
}

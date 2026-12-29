package com.lianpayhub.web.admin;

import jakarta.validation.constraints.NotNull;

public class BindDeviceUserRequest {
    @NotNull
    private Long userId;

    public Long userId() {
        return userId;
    }
}

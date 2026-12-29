package com.lianpayhub.web.admin;

import com.lianpayhub.domain.user.BindType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class CreateUserAppBindingRequest {
    @NotNull
    private Long userId;
    @NotBlank
    private String appId;
    private BindType bindType;

    public Long userId() {
        return userId;
    }

    public String appId() {
        return appId;
    }

    public BindType bindType() {
        return bindType;
    }
}

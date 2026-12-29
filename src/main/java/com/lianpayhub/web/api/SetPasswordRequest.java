package com.lianpayhub.web.api;

import jakarta.validation.constraints.NotBlank;

public class SetPasswordRequest {
    @NotBlank
    private String password;

    public String password() { return password; }
}

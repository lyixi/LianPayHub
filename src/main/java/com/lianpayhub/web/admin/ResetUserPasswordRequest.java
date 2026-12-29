package com.lianpayhub.web.admin;

import jakarta.validation.constraints.NotBlank;

public class ResetUserPasswordRequest {
    @NotBlank
    private String password;

    public String password() { return password; }
}

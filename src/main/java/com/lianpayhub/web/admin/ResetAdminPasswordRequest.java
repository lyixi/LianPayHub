package com.lianpayhub.web.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class ResetAdminPasswordRequest {
    @NotBlank
    @Size(min = 8, max = 64)
    private String newPassword;

    public String newPassword() { return newPassword; }
}

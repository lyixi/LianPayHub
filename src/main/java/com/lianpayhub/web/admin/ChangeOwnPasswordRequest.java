package com.lianpayhub.web.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class ChangeOwnPasswordRequest {
    @NotBlank
    private String oldPassword;
    @NotBlank
    @Size(min = 8, max = 64)
    private String newPassword;

    public String oldPassword() { return oldPassword; }
    public String newPassword() { return newPassword; }
}

package com.lianpayhub.web.api;

import com.lianpayhub.security.AppScopedRequest;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public class ResetUserPasswordRequest implements AppScopedRequest {
    @NotBlank private String appId;
    @NotBlank @Pattern(regexp = "^1\\d{10}$", message = "手机号格式不正确") private String mobile;
    @NotBlank private String code;
    @NotBlank private String newPassword;

    public String appId() { return appId; }
    public String mobile() { return mobile; }
    public String code() { return code; }
    public String newPassword() { return newPassword; }
}

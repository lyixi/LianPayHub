package com.lianpayhub.web.api;

import com.lianpayhub.security.AppScopedRequest;
import jakarta.validation.constraints.NotBlank;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "账号密码登录请求")
public class AppPasswordLoginRequest implements AppScopedRequest {
    @Schema(description = "APP 标识", example = "demo-app", required = true)
    @NotBlank
    private String appId;
    @Schema(description = "用户名或手机号", example = "alice", required = true)
    @NotBlank
    private String account;
    @Schema(description = "账号密码", required = true, format = "password")
    @NotBlank
    private String password;
    @Schema(description = "设备标识，用于设备会话管理", example = "device-001")
    private String deviceCode;

    public String appId() { return appId; }
    public String account() { return account; }
    public String password() { return password; }
    public String deviceCode() { return deviceCode; }
    public String getAppId() { return appId; }
    public String getAccount() { return account; }
    public String getPassword() { return password; }
    public String getDeviceCode() { return deviceCode; }
}

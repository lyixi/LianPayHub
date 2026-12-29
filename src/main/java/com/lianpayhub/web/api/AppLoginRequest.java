package com.lianpayhub.web.api;

import com.lianpayhub.security.AppScopedRequest;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "手机号验证码登录请求")
public class AppLoginRequest implements AppScopedRequest {
    @Schema(description = "APP 标识", example = "demo-app", required = true)
    @NotBlank
    private String appId;
    @Schema(description = "手机号", example = "13800000001", required = true, pattern = "^1\\d{10}$")
    @NotBlank
    @Pattern(regexp = "^1\\d{10}$", message = "手机号格式不正确")
    private String mobile;
    @Schema(description = "短信验证码；短信验证关闭时可不传", example = "123456")
    private String code;
    @Schema(description = "设备标识，用于设备会话管理", example = "device-001")
    private String deviceCode;

    public String appId() { return appId; }
    public String mobile() { return mobile; }
    public String code() { return code; }
    public String deviceCode() { return deviceCode; }
    public String getAppId() { return appId; }
    public String getMobile() { return mobile; }
    public String getCode() { return code; }
    public String getDeviceCode() { return deviceCode; }
}

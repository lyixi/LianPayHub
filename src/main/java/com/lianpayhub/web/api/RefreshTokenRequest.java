package com.lianpayhub.web.api;

import jakarta.validation.constraints.NotBlank;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Refresh Token 请求")
public class RefreshTokenRequest {
    @Schema(description = "登录或上次刷新返回的 Refresh Token", required = true)
    @NotBlank
    private String refreshToken;

    public String refreshToken() { return refreshToken; }
    public String getRefreshToken() { return refreshToken; }
}

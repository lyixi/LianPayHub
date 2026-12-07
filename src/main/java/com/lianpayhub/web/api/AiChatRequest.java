package com.lianpayhub.web.api;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "后台托管 AI 聊天请求。使用管理员配置的平台凭据；用户自带 Key 应由客户端直连供应商")
public class AiChatRequest {
    @Schema(description = "当前登录会话所属 APP", example = "1003", required = true)
    @NotBlank
    @Size(max = 64)
    private String appId;
    @Schema(description = "可选功能路径", example = "jurnal/parse")
    private String feature;
    public String getFeature() { return feature; }
    @Schema(description = "供应商代码；不传时使用 APP 默认平台", example = "acedata")
    private String providerCode;
    @Schema(description = "APP 已启用的平台配置 ID；同模型多平台时用于精确选择")
    private Long platformId;
    @Schema(description = "模型标识；不传时使用账号首选模型，再使用 APP 默认模型", example = "gpt-4o-mini")
    @Size(max = 191)
    private String model;
    @Schema(description = "用户消息", required = true)
    @NotBlank
    private String message;
    @Schema(description = "是否请求流式输出；部分供应商暂不支持", defaultValue = "false")
    private boolean stream;
    @Schema(description = "可选图片 URL", format = "uri")
    private String imageUrl;

    public String appId() { return appId; }
    public String providerCode() { return providerCode; }
    public Long platformId() { return platformId; }
    public String model() { return model; }
    public String message() { return message; }
    public boolean stream() { return stream; }
    public String imageUrl() { return imageUrl; }
    public String getAppId() { return appId; }
    public String getProviderCode() { return providerCode; }
    public Long getPlatformId() { return platformId; }
    public String getModel() { return model; }
    public String getMessage() { return message; }
    public boolean isStream() { return stream; }
    public String getImageUrl() { return imageUrl; }
}

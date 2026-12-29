package com.lianpayhub.web.api;

import com.lianpayhub.security.AppScopedRequest;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "后台托管 AI 聊天请求。使用管理员配置的平台凭据；用户自带 Key 应由客户端直连供应商")
public class AiChatRequest implements AppScopedRequest {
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
    @Schema(description = "单条用户消息，与 messages 二选一")
    private String message;
    @jakarta.validation.Valid
    @Size(min = 1, max = 128)
    private java.util.List<Message> messages;
    @com.fasterxml.jackson.annotation.JsonProperty("max_completion_tokens")
    @com.fasterxml.jackson.annotation.JsonAlias({"max_tokens", "max_output_tokens"})
    @jakarta.validation.constraints.Min(1)
    @Schema(description = "最大输出 token 数。DeepSeek 转发时使用 max_tokens", example = "8192")
    private Integer maxCompletionTokens;

    public static class Message {
        @NotBlank
        @jakarta.validation.constraints.Pattern(regexp = "system|developer|user|assistant")
        public String role;
        @NotBlank
        @Size(max = 128000)
        public String content;
    }

    @jakarta.validation.constraints.AssertTrue(message = "请提供 message 或 messages，且 imageUrl 仅可与 message 一起使用")
    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isMessageInputValid() {
        return messages == null ? message != null && !message.trim().isEmpty()
                : message == null && imageUrl == null && messages.stream().allMatch(java.util.Objects::nonNull);
    }
    @Schema(description = "是否请求流式输出；部分供应商暂不支持", defaultValue = "false")
    private boolean stream;
    @Schema(description = "可选图片 URL", format = "uri")
    private String imageUrl;
    @com.fasterxml.jackson.annotation.JsonProperty("response_format")
    @jakarta.validation.Valid
    private ResponseFormat responseFormat;

    public static class ResponseFormat {
        @NotBlank
        @jakarta.validation.constraints.Pattern(regexp = "json_object|json_schema")
        @Schema(description = "DeepSeek 与 MoaCode GPT 支持 json_object。json_schema 由 MoaCode GPT 支持", allowableValues = {"json_object", "json_schema"}, example = "json_object")
        public String type;

        @com.fasterxml.jackson.annotation.JsonProperty("json_schema")
        @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
        @jakarta.validation.Valid
        @Schema(description = "type 为 json_schema 时必填")
        public StructuredOutput jsonSchema;

        @jakarta.validation.constraints.AssertTrue(message = "仅 json_schema 模式需要 json_schema 配置")
        @com.fasterxml.jackson.annotation.JsonIgnore
        public boolean isSchemaConfigurationValid() {
            return "json_schema".equals(type) == (jsonSchema != null);
        }
    }

    public static class StructuredOutput {
        @NotBlank
        @jakarta.validation.constraints.Pattern(regexp = "[A-Za-z0-9_-]{1,64}")
        @Schema(example = "diary_result")
        public String name;
        @Size(max = 1024)
        public String description;
        @Schema(description = "上游支持的 JSON Schema，根类型须为 object", type = "object",
                example = "{\"type\":\"object\",\"properties\":{\"summary\":{\"type\":\"string\"}},\"required\":[\"summary\"],\"additionalProperties\":false}")
        public com.fasterxml.jackson.databind.JsonNode schema;
        @Schema(description = "由上游启用严格结构约束", defaultValue = "true")
        public Boolean strict = true;

        @jakarta.validation.constraints.AssertTrue(message = "json_schema.schema 必须是根类型为 object 的 JSON Schema")
        @com.fasterxml.jackson.annotation.JsonIgnore
        public boolean isObjectSchema() {
            return schema != null && schema.isObject() && "object".equals(schema.path("type").asText());
        }
    }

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
    public ResponseFormat getResponseFormat() { return responseFormat; }
    public java.util.List<Message> getMessages() { return messages; }
    public Integer getMaxCompletionTokens() { return maxCompletionTokens; }
}

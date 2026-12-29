package com.lianpayhub.web.api;

import com.lianpayhub.security.AppScopedRequest;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "统一向量生成请求；model 从 GET /api/ai/models 的 embedding 类型选择")
public class AiEmbeddingRequest implements AppScopedRequest {
    @NotBlank @Size(max = 64) private String appId;
    @Schema(description = "可选功能路径", example = "summary/day")
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    private String feature;
    public String getFeature() { return feature; }
    @NotBlank @Size(max = 191) private String model;
    private Long platformId;
    @Schema(description = "一条文本或文本数组；最多 128 条，总长度最多 128000 字符", required = true)
    private Object input;
    @Schema(description = "可选输出维度，范围 1-3072", example = "1536")
    private Integer dimensions;
    @Schema(description = "向量编码格式：float 或 base64", example = "float")
    @JsonProperty("encoding_format") private String encodingFormat;

    @Override public String appId() { return appId; }
    public String getAppId() { return appId; }
    public String getModel() { return model; }
    public Long getPlatformId() { return platformId; }
    public Object getInput() { return input; }
    public Integer getDimensions() { return dimensions; }
    public String getEncodingFormat() { return encodingFormat; }
}

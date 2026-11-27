package com.lianpayhub.service.ai;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

@Schema(description = "统一向量响应；与上游供应商格式无关")
public class AiEmbeddingResult {
    private final String object;
    private final List<Vector> data;
    private final String model;
    private final Usage usage;
    private final String requestId;
    private final Long platformId;
    private final String providerCode;
    private final Billing billing;

    @JsonCreator
    public AiEmbeddingResult(@JsonProperty("object") String object, @JsonProperty("data") List<Vector> data,
                             @JsonProperty("model") String model, @JsonProperty("usage") Usage usage,
                             @JsonProperty("requestId") String requestId, @JsonProperty("platformId") Long platformId,
                             @JsonProperty("providerCode") String providerCode, @JsonProperty("billing") Billing billing) {
        this.object = object; this.data = data; this.model = model; this.usage = usage;
        this.requestId = requestId; this.platformId = platformId; this.providerCode = providerCode; this.billing = billing;
    }

    public String getObject() { return object; }
    public List<Vector> getData() { return data; }
    public String getModel() { return model; }
    public Usage getUsage() { return usage; }
    public String getRequestId() { return requestId; }
    public Long getPlatformId() { return platformId; }
    public String getProviderCode() { return providerCode; }
    public Billing getBilling() { return billing; }

    public static class Vector {
        private final int index;
        private final Object embedding;

        @JsonCreator
        public Vector(@JsonProperty("index") int index, @JsonProperty("embedding") Object embedding) {
            this.index = index; this.embedding = embedding;
        }
        public int getIndex() { return index; }
        @Schema(description = "float 格式为数字数组；base64 格式为字符串")
        public Object getEmbedding() { return embedding; }
    }

    public static class Usage {
        private final long inputTokens;
        private final long totalTokens;
        @JsonCreator
        public Usage(@JsonProperty("inputTokens") long inputTokens, @JsonProperty("totalTokens") long totalTokens) {
            this.inputTokens = inputTokens; this.totalTokens = totalTokens;
        }
        public long getInputTokens() { return inputTokens; }
        public long getTotalTokens() { return totalTokens; }
    }

    public static class Billing {
        private final String unit;
        private final BigDecimal pointsCharged;
        private final BigDecimal pointsRemaining;
        private final BigDecimal aceCredits;
        private final BigDecimal multiplier;

        @JsonCreator
        public Billing(@JsonProperty("unit") String unit,
                       @JsonProperty("pointsCharged") BigDecimal pointsCharged,
                       @JsonProperty("pointsRemaining") BigDecimal pointsRemaining,
                       @JsonProperty("aceCredits") BigDecimal aceCredits,
                       @JsonProperty("multiplier") BigDecimal multiplier) {
            this.unit = unit; this.pointsCharged = pointsCharged; this.pointsRemaining = pointsRemaining;
            this.aceCredits = aceCredits; this.multiplier = multiplier;
        }
        public String getUnit() { return unit; }
        public BigDecimal getPointsCharged() { return pointsCharged; }
        public BigDecimal getPointsRemaining() { return pointsRemaining; }
        public BigDecimal getAceCredits() { return aceCredits; }
        public BigDecimal getMultiplier() { return multiplier; }
    }
}

package com.lianpayhub.service.ai;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "AI 点数流水")
public class AiPointTransaction {
    private final Long id;
    @Schema(description = "消费或调整来源 APP；账号级发放为空或 ADMIN")
    private final String appId;
    @Schema(description = "流水类型", allowableValues = {"GRANT", "CONSUME"})
    private final String type;
    @Schema(description = "功能名称或 ACE 操作名称")
    private final String featureName;
    private final String feature;
    private final String model;
    @Schema(description = "点数变化；入账为正，扣费为负")
    private final BigDecimal deltaPoints;
    private final BigDecimal balanceAfter;
    private final BigDecimal aceCredits;
    private final BigDecimal multiplier;
    @Schema(description = "对应请求 ID；同一次请求的扣费流水可据此关联")
    private final String requestId;
    private final LocalDateTime createdAt;

    public AiPointTransaction(Long id, String appId, String type, String featureName, String feature, String model, BigDecimal deltaPoints,
                              BigDecimal balanceAfter, BigDecimal aceCredits, BigDecimal multiplier,
                              String requestId, LocalDateTime createdAt) {
        this.id = id;
        this.appId = appId;
        this.type = type;
        this.featureName = featureName;
        this.feature = feature;
        this.model = model;
        this.deltaPoints = deltaPoints;
        this.balanceAfter = balanceAfter;
        this.aceCredits = aceCredits;
        this.multiplier = multiplier;
        this.requestId = requestId;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public String getAppId() { return appId; }
    public String getType() { return type; }
    public String getFeatureName() { return featureName; }
    public String getFeature() { return feature; }
    public String getModel() { return model; }
    public BigDecimal getDeltaPoints() { return deltaPoints; }
    public BigDecimal getBalanceAfter() { return balanceAfter; }
    public BigDecimal getAceCredits() { return aceCredits; }
    public BigDecimal getMultiplier() { return multiplier; }
    public String getRequestId() { return requestId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}

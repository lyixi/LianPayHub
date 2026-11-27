package com.lianpayhub.service.ai;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

@Schema(description = "当前用户账号的 AI 点数余额摘要，跨 APP 共用")
public class AiPointsSummary {
    @Schema(description = "点数单位", example = "AI_POINT")
    private final String unit = "AI_POINT";
    @Schema(description = "当前可用余额")
    private final BigDecimal balancePoints;
    @Schema(description = "累计入账点数")
    private final BigDecimal totalGrantedPoints;
    @Schema(description = "累计扣减点数，使用正数表示")
    private final BigDecimal totalSpentPoints;
    @Schema(description = "当前 APP 的默认、首选及生效模型；账号点数本身跨 APP 共用")
    private final AiModelSelection modelSelection;

    public AiPointsSummary(BigDecimal balancePoints, BigDecimal totalGrantedPoints, BigDecimal totalSpentPoints) {
        this(balancePoints, totalGrantedPoints, totalSpentPoints, null);
    }

    public AiPointsSummary(BigDecimal balancePoints, BigDecimal totalGrantedPoints, BigDecimal totalSpentPoints,
                           AiModelSelection modelSelection) {
        this.balancePoints = balancePoints;
        this.totalGrantedPoints = totalGrantedPoints;
        this.totalSpentPoints = totalSpentPoints;
        this.modelSelection = modelSelection;
    }

    public String getUnit() { return unit; }
    public BigDecimal getBalancePoints() { return balancePoints; }
    public BigDecimal getTotalGrantedPoints() { return totalGrantedPoints; }
    public BigDecimal getTotalSpentPoints() { return totalSpentPoints; }
    public AiModelSelection getModelSelection() { return modelSelection; }
}

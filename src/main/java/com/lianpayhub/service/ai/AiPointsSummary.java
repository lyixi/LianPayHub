package com.lianpayhub.service.ai;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "当前用户账号的 AI 点数余额摘要，跨 APP 共用")
public class AiPointsSummary {
    @Schema(description = "点数单位", example = "AI_POINT")
    private final String unit = "AI_POINT";
    @Schema(description = "当前可用余额")
    private final long balancePoints;
    @Schema(description = "累计入账点数")
    private final long totalGrantedPoints;
    @Schema(description = "累计扣减点数，使用正数表示")
    private final long totalSpentPoints;

    public AiPointsSummary(long balancePoints, long totalGrantedPoints, long totalSpentPoints) {
        this.balancePoints = balancePoints;
        this.totalGrantedPoints = totalGrantedPoints;
        this.totalSpentPoints = totalSpentPoints;
    }

    public String getUnit() { return unit; }
    public long getBalancePoints() { return balancePoints; }
    public long getTotalGrantedPoints() { return totalGrantedPoints; }
    public long getTotalSpentPoints() { return totalSpentPoints; }
}

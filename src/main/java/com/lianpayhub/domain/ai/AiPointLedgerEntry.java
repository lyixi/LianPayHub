package com.lianpayhub.domain.ai;

import com.lianpayhub.domain.BaseEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "ai_point_ledger", indexes = {
        @Index(name = "uk_ai_point_ledger_request", columnList = "request_key", unique = true),
        @Index(name = "idx_ai_point_ledger_user_app", columnList = "user_id,app_id,created_at"),
        @Index(name = "idx_ai_usage_type_id", columnList = "entry_type,id"),
        @Index(name = "idx_ai_usage_platform_type", columnList = "platform_id,entry_type,id"),
        @Index(name = "idx_ai_usage_app_type", columnList = "app_id,entry_type,id")
})
public class AiPointLedgerEntry extends BaseEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id", nullable = false)
    private Long userId;
    @Column(name = "app_id", nullable = false, length = 64)
    private String appId;
    @Column(name = "wallet_id", nullable = false, length = 64, columnDefinition = "varchar(64) default '__ACCOUNT__'")
    private String walletId = "__ACCOUNT__";

    public AiPointLedgerEntry inWallet(String id) {
        walletId = id;
        return this;
    }
    @Column(name = "platform_id")
    private Long platformId;
    @Column(name = "request_key", nullable = false, length = 128)
    private String requestKey;
    @Column(name = "operation_id", length = 128)
    private String operationId;

    @Column(name = "feature_path", length = 191)
    private String featurePath;

    @Column(name = "feature_label", length = 1024)
    private String featureLabel;

    public String getFeaturePath() { return featurePath; }
    public String getFeatureLabel() { return featureLabel; }
    public void classify(String path, String label) {
        this.featurePath = path;
        this.featureLabel = label;
    }
    @Column(name = "model_name", length = 191)
    private String modelName;
    @Column(name = "ace_credits", precision = 18, scale = 8)
    private java.math.BigDecimal aceCredits;
    @Column(name = "multiplier", precision = 12, scale = 6)
    private java.math.BigDecimal multiplier;
    @Column(name = "delta_points", nullable = false, precision = 24, scale = 6)
    private java.math.BigDecimal deltaPoints;
    @Column(name = "balance_after", nullable = false, precision = 24, scale = 6)
    private java.math.BigDecimal balanceAfter;
    @Column(name = "entry_type", nullable = false, length = 24)
    private String entryType;

    protected AiPointLedgerEntry() {}
    public AiPointLedgerEntry(Long userId, String appId, Long platformId, String requestKey,
                              String operationId, String modelName, java.math.BigDecimal aceCredits,
                              java.math.BigDecimal multiplier, java.math.BigDecimal deltaPoints,
                              java.math.BigDecimal balanceAfter,
                              String entryType) {
        this.userId = userId; this.appId = appId; this.platformId = platformId;
        this.requestKey = requestKey; this.operationId = operationId; this.modelName = modelName;
        this.aceCredits = aceCredits; this.multiplier = multiplier;
        this.deltaPoints = AiPointAmount.require(deltaPoints);
        this.balanceAfter = AiPointAmount.require(balanceAfter); this.entryType = entryType;
    }
    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getAppId() { return appId; }
    public Long getPlatformId() { return platformId; }
    public String getRequestKey() { return requestKey; }
    public String getOperationId() { return operationId; }
    public String getModelName() { return modelName; }
    public java.math.BigDecimal getAceCredits() { return aceCredits; }
    public java.math.BigDecimal getMultiplier() { return multiplier; }
    public java.math.BigDecimal getDeltaPoints() { return deltaPoints; }
    public java.math.BigDecimal getBalanceAfter() { return balanceAfter; }
    public String getEntryType() { return entryType; }
}

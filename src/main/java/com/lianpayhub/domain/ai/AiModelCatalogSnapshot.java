package com.lianpayhub.domain.ai;

import java.time.LocalDateTime;
import jakarta.persistence.*;

/** One atomic, last-known-good model/price catalog per configured platform. */
@Entity
@Table(name = "ai_model_catalog_snapshot")
public class AiModelCatalogSnapshot {
    @Id @Column(name = "platform_id") private Long platformId;
    @Lob @Column(name = "models_json", columnDefinition = "LONGTEXT") private String modelsJson;
    @Column(name = "last_success_at") private LocalDateTime lastSuccessAt;
    @Column(name = "last_attempt_at") private LocalDateTime lastAttemptAt;
    @Column(name = "last_error", length = 240) private String lastError;
    protected AiModelCatalogSnapshot() {}
    public AiModelCatalogSnapshot(Long platformId) { this.platformId = platformId; }
    public void succeed(String modelsJson) {
        this.modelsJson = modelsJson;
        this.lastSuccessAt = LocalDateTime.now();
        this.lastAttemptAt = this.lastSuccessAt;
        this.lastError = null;
    }
    public void fail(String error) { this.lastAttemptAt = LocalDateTime.now(); this.lastError = error; }
    public Long getPlatformId() { return platformId; }
    public String getModelsJson() { return modelsJson; }
    public LocalDateTime getLastSuccessAt() { return lastSuccessAt; }
    public LocalDateTime getLastAttemptAt() { return lastAttemptAt; }
    public String getLastError() { return lastError; }
}

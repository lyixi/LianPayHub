package com.lianpayhub.domain.ai;

import com.lianpayhub.domain.BaseEntity;
import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "ace_model_price", indexes = {
        @Index(name = "uk_ace_model_price_key", columnList = "model_key", unique = true),
        @Index(name = "idx_ace_model_price_modality", columnList = "modality,active")
})
public class AceModelPrice extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "model_key", nullable = false, length = 191)
    private String modelKey;

    @Column(name = "model_name", nullable = false, length = 191)
    private String modelName;

    @Column(name = "provider_name", length = 128)
    private String providerName;

    @Column(name = "modality", nullable = false, length = 32)
    private String modality;

    @Column(name = "price_unit", length = 64)
    private String unit;

    @Column(name = "pricing_kind", length = 32)
    private String pricingKind;

    @Lob
    @Column(name = "pricing_json", nullable = false, columnDefinition = "LONGTEXT")
    private String pricingJson;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "last_synced_at", nullable = false)
    private LocalDateTime lastSyncedAt;

    protected AceModelPrice() {}

    public AceModelPrice(String modelKey, String modelName, String providerName, String modality,
                         String unit, String pricingKind, String pricingJson) {
        update(modelName, providerName, modality, unit, pricingKind, pricingJson);
        this.modelKey = modelKey;
        this.active = true;
    }

    public void update(String modelName, String providerName, String modality, String unit,
                       String pricingKind, String pricingJson) {
        this.modelName = modelName;
        this.providerName = providerName;
        this.modality = modality;
        this.unit = unit;
        this.pricingKind = pricingKind;
        this.pricingJson = pricingJson;
        this.active = true;
        this.lastSyncedAt = LocalDateTime.now();
    }

    public void deactivate() { this.active = false; }
    public Long getId() { return id; }
    public String getModelKey() { return modelKey; }
    public String getModelName() { return modelName; }
    public String getProviderName() { return providerName; }
    public String getModality() { return modality; }
    public String getUnit() { return unit; }
    public String getPricingKind() { return pricingKind; }
    public String getPricingJson() { return pricingJson; }
    public boolean isActive() { return active; }
    public LocalDateTime getLastSyncedAt() { return lastSyncedAt; }
}

package com.lianpayhub.domain.ai;

import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "ai_point_benefit_defaults")
public class PointBenefitDefaults {
    @Id
    private Integer id;
    @Embedded
    private PointBenefits benefits;

    protected PointBenefitDefaults() {}

    public PointBenefitDefaults(int id, PointBenefits benefits) {
        this.id = id;
        this.benefits = benefits;
    }

    public PointBenefits getBenefits() { return benefits; }
}

package com.lianpayhub.domain.ai;

import javax.persistence.Embedded;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;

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

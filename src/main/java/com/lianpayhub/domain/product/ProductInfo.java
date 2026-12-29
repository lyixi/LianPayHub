package com.lianpayhub.domain.product;

import com.lianpayhub.domain.BaseEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "product_info", indexes = {
        @Index(name = "uk_product_info_app_code", columnList = "app_id,product_code", unique = true),
        @Index(name = "idx_product_info_app", columnList = "app_id"),
        @Index(name = "uk_product_app_type_subtype", columnList = "app_id,product_type,subtype_id", unique = true)
})
public class ProductInfo extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "app_id", nullable = false, length = 64)
    private String appId;

    @Column(name = "product_code", nullable = false, length = 64)
    private String productCode;

    @Column(name = "product_name", nullable = false, length = 128)
    private String productName;

    @Enumerated(EnumType.STRING)
    @Column(name = "product_type", nullable = false, length = 32)
    private ProductType productType;

    @Column(name = "subtype_id")
    private Integer subtypeId;

    @Column(name = "membership_type", length = 64)
    private String membershipType;

    @Column(name = "membership_level")
    private Integer membershipLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "fulfillment_type", nullable = false, length = 32)
    private FulfillmentType fulfillmentType;

    @Column(name = "description", length = 512)
    private String description;

    @Column(name = "benefits_text", length = 2000)
    private String benefitsText;

    @Column(name = "display_group", length = 64)
    private String displayGroup;

    @Column(name = "purchase_limit")
    private Integer purchaseLimit;

    @Enumerated(EnumType.STRING)
    @Column(name = "point_validity_unit", length = 16)
    private PointValidityUnit pointValidityUnit;

    @Column(name = "point_validity_amount")
    private Integer pointValidityAmount;

    @Column(name = "point_daily", precision = 18, scale = 6)
    private java.math.BigDecimal pointDaily;

    @Column(name = "point_weekly", precision = 18, scale = 6)
    private java.math.BigDecimal pointWeekly;

    @Column(name = "point_monthly", precision = 18, scale = 6)
    private java.math.BigDecimal pointMonthly;

    @Convert(converter = com.lianpayhub.domain.ai.PointBenefitTermsConverter.class)
    @Column(name = "point_terms", length = 4096)
    private com.lianpayhub.domain.ai.PointBenefits.Terms pointTerms;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ProductStatus status = ProductStatus.ENABLED;

    protected ProductInfo() {
    }

    public ProductInfo(String appId, String productCode, String productName, ProductType productType,
                       FulfillmentType fulfillmentType, String description, String benefitsText, Integer sortOrder) {
        this.appId = appId;
        this.productCode = productCode;
        this.productName = productName;
        this.productType = productType;
        this.fulfillmentType = fulfillmentType;
        this.description = description;
        this.benefitsText = benefitsText;
        this.sortOrder = sortOrder == null ? 0 : sortOrder;
    }

    public Long getId() { return id; }
    public String getAppId() { return appId; }
    public String getProductCode() { return productCode; }
    public String getProductName() { return productName; }
    public ProductType getProductType() { return productType; }
    public Integer getSubtypeId() { return subtypeId; }
    public void setSubtypeId(Integer subtypeId) { this.subtypeId = subtypeId; }
    public String getMembershipType() {
        if (!productType.isMembership()) return null;
        if (membershipType != null) return membershipType;
        String prefix = productType == ProductType.PERMANENT_ACCESS ? "permanent" : "vip";
        return subtypeId == null || subtypeId == 0 ? prefix : prefix + "_" + subtypeId;
    }
    public Integer getMembershipLevel() {
        return productType.isMembership() ? (membershipLevel == null ? Integer.valueOf(1) : membershipLevel) : null;
    }
    public void setMembershipLevel(Integer membershipLevel) { this.membershipLevel = membershipLevel; }
    public FulfillmentType getFulfillmentType() { return fulfillmentType; }
    public String getDescription() { return description; }
    public String getBenefitsText() { return benefitsText; }
    public String getDisplayGroup() { return displayGroup; }
    public void setDisplayGroup(String displayGroup) { this.displayGroup = displayGroup; }
    public Integer getPurchaseLimit() { return purchaseLimit; }
    public void setPurchaseLimit(Integer purchaseLimit) { this.purchaseLimit = purchaseLimit; }
    public PointValidityUnit getPointValidityUnit() { return pointValidityUnit; }
    public Integer getPointValidityAmount() { return pointValidityAmount; }
    public void setPointValidity(PointValidityUnit unit, Integer amount) {
        pointValidityUnit = unit;
        pointValidityAmount = amount;
    }
    public com.lianpayhub.domain.ai.PointBenefits getPointBenefits() {
        com.lianpayhub.domain.ai.PointBenefits points =
                new com.lianpayhub.domain.ai.PointBenefits(null, pointDaily, pointWeekly, pointMonthly);
        points.terms = pointTerms;
        return points;
    }

    public void setPointBenefits(com.lianpayhub.domain.ai.PointBenefits points) {
        pointDaily = points.daily;
        pointWeekly = points.weekly;
        pointMonthly = points.monthly;
        if (points.terms != null) pointTerms = points.terms;
    }
    public Integer getSortOrder() { return sortOrder; }
    public ProductStatus getStatus() { return status; }

    public void update(String productName, String description, String benefitsText, Integer sortOrder) {
        this.productName = productName;
        this.description = description;
        this.benefitsText = benefitsText;
        this.sortOrder = sortOrder == null ? 0 : sortOrder;
    }

    public void configureIdentity(String appId, String productCode, ProductType type, Integer subtypeId) {
        if (!this.appId.equals(appId) || productType != type || !java.util.Objects.equals(this.subtypeId, subtypeId))
            membershipType = null;
        if (productType.isMembership() && !type.isMembership()) {
            membershipLevel = null;
            pointDaily = null;
            pointWeekly = null;
            pointMonthly = null;
        }
        if (productType == ProductType.AI_CREDITS && type != ProductType.AI_CREDITS) setPointValidity(null, null);
        this.appId = appId;
        this.productCode = productCode;
        this.productType = type;
        this.fulfillmentType = type.fulfillment();
        this.subtypeId = subtypeId;
    }

    public void changeStatus(ProductStatus status) {
        this.status = status;
    }
}

package com.lianpayhub.domain.app;

import com.lianpayhub.domain.BaseEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "app_info", indexes = {
        @Index(name = "idx_app_info_app_id", columnList = "app_id", unique = true)
})
public class AppInfo extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "app_id", nullable = false, length = 64, unique = true)
    private String appId;

    @Column(name = "app_name", nullable = false, length = 128)
    private String appName;

    @Column(name = "app_secret_hash", nullable = false, length = 128)
    private String appSecretHash;

    @Column(name = "app_secret_version", nullable = false)
    private Integer appSecretVersion = 1;

    @Enumerated(EnumType.STRING)
    @Column(name = "app_type", nullable = false, length = 32)
    private AppType appType;

    @Column(name = "need_mobile_login", nullable = false)
    private boolean needMobileLogin;

    @Column(name = "need_device_vip", nullable = false)
    private boolean needDeviceVip;

    @Column(name = "allow_password_login", nullable = false)
    private boolean allowPasswordLogin;

    @Column(name = "single_app_account", nullable = false)
    private boolean singleAppAccount;

    @Column(name = "allow_avatar_upload", nullable = false)
    private boolean allowAvatarUpload = true;

    @Column(name = "access_token_minutes", nullable = false)
    private Integer accessTokenMinutes = 30;

    @Column(name = "refresh_token_minutes", nullable = false)
    private Integer refreshTokenMinutes = 43200;

    @Column(name = "enable_user_ai_key", nullable = false)
    private boolean enableUserAiKey;

    @Column(name = "default_ai_quota_units", nullable = false)
    private Long defaultAiQuotaUnits = 0L;

    @Column(name = "default_ai_provider_code", length = 64)
    private String defaultAiProviderCode;

    @Column(name = "default_ai_group_id", length = 128)
    private String defaultAiGroupId;

    @Column(name = "ai_feature_labels", columnDefinition = "TEXT")
    private String aiFeatureLabels;

    @Column(name = "vip_purchase_enabled", nullable = false)
    private boolean vipPurchaseEnabled;

    @Column(name = "points_purchase_enabled", nullable = false)
    private boolean pointsPurchaseEnabled;

    @Column(name = "manual_payment_instructions", length = 1000)
    private String manualPaymentInstructions;

    public String getManualPaymentInstructions() { return manualPaymentInstructions; }

    public void setManualPaymentInstructions(String instructions) {
        manualPaymentInstructions = instructions == null || instructions.trim().isEmpty() ? null : instructions.trim();
    }

    @Column(name = "purchase_support_url", length = 512)
    private String purchaseSupportUrl;

    public String getPurchaseSupportUrl() { return purchaseSupportUrl; }

    public void setPurchaseSupportUrl(String url) {
        purchaseSupportUrl = url == null || url.trim().isEmpty() ? null : url.trim();
    }

    @Column(name = "point_validity_days", nullable = false, columnDefinition = "int default 365")
    private int pointValidityDays = 365;

    @Column(name = "independent_point_wallet", nullable = false, columnDefinition = "bit(1) default 0")
    private boolean independentPointWallet;

    @Embedded
    private com.lianpayhub.domain.ai.PointBenefits pointBenefits;

    public com.lianpayhub.domain.ai.PointBenefits getPointBenefits() { return pointBenefits; }
    public void setPointBenefits(com.lianpayhub.domain.ai.PointBenefits value) { pointBenefits = value; }

    public boolean isIndependentPointWallet() { return independentPointWallet; }

    public void setIndependentPointWallet(boolean value) { independentPointWallet = value; }

    @Column(name = "shared_membership", nullable = false, columnDefinition = "bit(1) default 0")
    private boolean sharedMembership;

    public boolean isSharedMembership() { return sharedMembership; }

    public void setSharedMembership(boolean value) { sharedMembership = value; }

    public int getPointValidityDays() { return pointValidityDays > 0 ? pointValidityDays : 365; }

    public void setPointValidityDays(int days) { pointValidityDays = days; }

    public boolean isVipPurchaseEnabled() { return vipPurchaseEnabled; }
    public boolean isPointsPurchaseEnabled() { return pointsPurchaseEnabled; }

    public void setPurchaseOptions(boolean vip, boolean points) {
        vipPurchaseEnabled = vip;
        pointsPurchaseEnabled = points;
    }

    @Column(name = "ai_type_defaults", columnDefinition = "TEXT")
    private String aiTypeDefaults;

    public String getAiTypeDefaults() { return aiTypeDefaults; }
    public void setAiTypeDefaults(String defaults) { aiTypeDefaults = defaults; }

    public String getAiFeatureLabels() { return aiFeatureLabels; }
    public void setAiFeatureLabels(String labels) { aiFeatureLabels = labels; }

    @Column(name = "default_ai_daily_limit", nullable = false)
    private Long defaultAiDailyLimit = 0L;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AppStatus status = AppStatus.ENABLED;

    protected AppInfo() {
    }

    public AppInfo(String appId, String appName, String appSecretHash, AppType appType,
                   boolean needMobileLogin, boolean needDeviceVip) {
        this(appId, appName, appSecretHash, appType, needMobileLogin, needDeviceVip, false, 0L, null, null, 0L);
    }

    public AppInfo(String appId, String appName, String appSecretHash, AppType appType,
                   boolean needMobileLogin, boolean needDeviceVip,
                   boolean enableUserAiKey, Long defaultAiQuotaUnits, String defaultAiProviderCode,
                   String defaultAiGroupId, Long defaultAiDailyLimit) {
        this(appId, appName, appSecretHash, appType, needMobileLogin, needDeviceVip, false, true,
                30, 43200, enableUserAiKey, defaultAiQuotaUnits, defaultAiProviderCode, defaultAiGroupId, defaultAiDailyLimit);
    }

    public AppInfo(String appId, String appName, String appSecretHash, AppType appType,
                   boolean needMobileLogin, boolean needDeviceVip,
                   boolean allowPasswordLogin, boolean allowAvatarUpload,
                   Integer accessTokenMinutes, Integer refreshTokenMinutes,
                   boolean enableUserAiKey, Long defaultAiQuotaUnits, String defaultAiProviderCode,
                   String defaultAiGroupId, Long defaultAiDailyLimit) {
        this(appId, appName, appSecretHash, appType, needMobileLogin, needDeviceVip, allowPasswordLogin,
                false, allowAvatarUpload, accessTokenMinutes, refreshTokenMinutes, enableUserAiKey,
                defaultAiQuotaUnits, defaultAiProviderCode, defaultAiGroupId, defaultAiDailyLimit);
    }

    public AppInfo(String appId, String appName, String appSecretHash, AppType appType,
                   boolean needMobileLogin, boolean needDeviceVip,
                   boolean allowPasswordLogin, boolean singleAppAccount, boolean allowAvatarUpload,
                   Integer accessTokenMinutes, Integer refreshTokenMinutes,
                   boolean enableUserAiKey, Long defaultAiQuotaUnits, String defaultAiProviderCode,
                   String defaultAiGroupId, Long defaultAiDailyLimit) {
        this.appId = appId;
        this.appName = appName;
        this.appSecretHash = appSecretHash;
        this.appType = appType;
        this.needMobileLogin = needMobileLogin;
        this.needDeviceVip = needDeviceVip;
        this.allowPasswordLogin = allowPasswordLogin;
        this.singleAppAccount = singleAppAccount;
        this.allowAvatarUpload = allowAvatarUpload;
        this.accessTokenMinutes = normalizeTokenMinutes(accessTokenMinutes, 30);
        this.refreshTokenMinutes = normalizeTokenMinutes(refreshTokenMinutes, 43200);
        this.enableUserAiKey = enableUserAiKey;
        this.defaultAiQuotaUnits = defaultAiQuotaUnits == null ? 0L : defaultAiQuotaUnits;
        this.defaultAiProviderCode = defaultAiProviderCode;
        this.defaultAiGroupId = defaultAiGroupId;
        this.defaultAiDailyLimit = defaultAiDailyLimit == null ? 0L : defaultAiDailyLimit;
    }

    public Long getId() {
        return id;
    }

    public String getAppId() {
        return appId;
    }

    public String getAppName() {
        return appName;
    }

    public AppType getAppType() {
        return appType;
    }

    public boolean isNeedMobileLogin() {
        return needMobileLogin;
    }

    public boolean isNeedDeviceVip() {
        return needDeviceVip;
    }

    public boolean isAllowPasswordLogin() {
        return allowPasswordLogin;
    }

    public boolean isSingleAppAccount() { return singleAppAccount; }
    public void setSingleAppAccount(boolean value) { this.singleAppAccount = value; }

    public boolean isAllowAvatarUpload() {
        return allowAvatarUpload;
    }

    public Integer getAccessTokenMinutes() { return accessTokenMinutes; }

    public Integer getRefreshTokenMinutes() { return refreshTokenMinutes; }

    public boolean isEnableUserAiKey() { return enableUserAiKey; }
    public Long getDefaultAiQuotaUnits() { return defaultAiQuotaUnits; }
    public String getDefaultAiProviderCode() { return defaultAiProviderCode; }
    public String getDefaultAiGroupId() { return defaultAiGroupId; }
    public Long getDefaultAiDailyLimit() { return defaultAiDailyLimit; }

    public AppStatus getStatus() {
        return status;
    }

    public Integer getAppSecretVersion() {
        return appSecretVersion;
    }

    @com.fasterxml.jackson.annotation.JsonIgnore
    public String getAppSecretHash() {
        return appSecretHash;
    }

    public void rename(String appName) {
        this.appName = appName;
    }

    public void update(String appName, boolean needMobileLogin, boolean needDeviceVip) {
        update(appName, needMobileLogin, needDeviceVip, allowPasswordLogin, allowAvatarUpload);
    }

    public void update(String appName, boolean needMobileLogin, boolean needDeviceVip,
                       boolean allowPasswordLogin, boolean allowAvatarUpload) {
        update(appName, needMobileLogin, needDeviceVip, allowPasswordLogin, allowAvatarUpload,
                accessTokenMinutes, refreshTokenMinutes);
    }

    public void update(String appName, boolean needMobileLogin, boolean needDeviceVip,
                       boolean allowPasswordLogin, boolean allowAvatarUpload,
                       Integer accessTokenMinutes, Integer refreshTokenMinutes) {
        this.appName = appName;
        this.needMobileLogin = needMobileLogin;
        this.needDeviceVip = needDeviceVip;
        this.allowPasswordLogin = allowPasswordLogin;
        this.allowAvatarUpload = allowAvatarUpload;
        this.accessTokenMinutes = normalizeTokenMinutes(accessTokenMinutes, 30);
        this.refreshTokenMinutes = normalizeTokenMinutes(refreshTokenMinutes, 43200);
    }

    public void updateAiSettings(boolean enableUserAiKey, Long defaultAiQuotaUnits, String defaultAiProviderCode,
                                 String defaultAiGroupId, Long defaultAiDailyLimit) {
        this.enableUserAiKey = enableUserAiKey;
        this.defaultAiQuotaUnits = defaultAiQuotaUnits == null ? 0L : defaultAiQuotaUnits;
        this.defaultAiProviderCode = defaultAiProviderCode;
        this.defaultAiGroupId = defaultAiGroupId;
        this.defaultAiDailyLimit = defaultAiDailyLimit == null ? 0L : defaultAiDailyLimit;
    }

    public void changeStatus(AppStatus status) {
        this.status = status;
    }

    public void resetSecret(String appSecretHash) {
        this.appSecretHash = appSecretHash;
        this.appSecretVersion = this.appSecretVersion + 1;
    }

    private Integer normalizeTokenMinutes(Integer minutes, int fallback) {
        if (minutes == null || minutes < 1) {
            return fallback;
        }
        return Math.min(minutes, 525600);
    }
}

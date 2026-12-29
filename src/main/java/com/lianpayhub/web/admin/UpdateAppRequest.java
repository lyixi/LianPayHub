package com.lianpayhub.web.admin;

import jakarta.validation.constraints.NotBlank;

public class UpdateAppRequest {
    @NotBlank
    private String appName;
    private boolean needMobileLogin;
    private boolean needDeviceVip;
    private boolean allowPasswordLogin;
    private Boolean singleAppAccount;
    private boolean allowAvatarUpload = true;
    private Integer accessTokenMinutes;
    private Integer refreshTokenMinutes;
    private boolean enableUserAiKey;
    private Long defaultAiQuotaUnits;
    private String defaultAiProviderCode;
    @jakarta.validation.Valid
    private AdminAccountPurchaseController.Options purchase;
    private java.util.List<com.lianpayhub.service.app.AppAccountScopeService.MergeChoice> accountMergeChoices;

    public AdminAccountPurchaseController.Options getPurchase() { return purchase; }
    public java.util.List<com.lianpayhub.service.app.AppAccountScopeService.MergeChoice> accountMergeChoices() {
        return accountMergeChoices;
    }

    public String appName() { return appName; }
    public boolean needMobileLogin() { return needMobileLogin; }
    public boolean needDeviceVip() { return needDeviceVip; }
    public boolean allowPasswordLogin() { return allowPasswordLogin; }
    public Boolean singleAppAccount() { return singleAppAccount; }
    public boolean allowAvatarUpload() { return allowAvatarUpload; }
    public Integer accessTokenMinutes() { return accessTokenMinutes; }
    public Integer refreshTokenMinutes() { return refreshTokenMinutes; }
    public boolean enableUserAiKey() { return enableUserAiKey; }
    public Long defaultAiQuotaUnits() { return defaultAiQuotaUnits; }
    public String defaultAiProviderCode() { return defaultAiProviderCode; }
}

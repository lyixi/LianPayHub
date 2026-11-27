package com.lianpayhub.service.app;

public class UpdateAppCommand {
    private final String appName;
    private final boolean needMobileLogin;
    private final boolean needDeviceVip;
    private final boolean allowPasswordLogin;
    private final Boolean singleAppAccount;
    private final boolean allowAvatarUpload;
    private final Integer accessTokenMinutes;
    private final Integer refreshTokenMinutes;
    private final boolean enableUserAiKey;
    private final Long defaultAiQuotaUnits;
    private final String defaultAiProviderCode;

    public UpdateAppCommand(String appName, boolean needMobileLogin, boolean needDeviceVip,
                            boolean enableUserAiKey, Long defaultAiQuotaUnits, String defaultAiProviderCode) {
        this(appName, needMobileLogin, needDeviceVip, false, null, true, 30, 43200,
                enableUserAiKey, defaultAiQuotaUnits, defaultAiProviderCode);
    }

    public UpdateAppCommand(String appName, boolean needMobileLogin, boolean needDeviceVip,
                            boolean allowPasswordLogin, Boolean singleAppAccount, boolean allowAvatarUpload,
                            Integer accessTokenMinutes, Integer refreshTokenMinutes,
                            boolean enableUserAiKey, Long defaultAiQuotaUnits, String defaultAiProviderCode) {
        this.appName = appName;
        this.needMobileLogin = needMobileLogin;
        this.needDeviceVip = needDeviceVip;
        this.allowPasswordLogin = allowPasswordLogin;
        this.singleAppAccount = singleAppAccount;
        this.allowAvatarUpload = allowAvatarUpload;
        this.accessTokenMinutes = accessTokenMinutes;
        this.refreshTokenMinutes = refreshTokenMinutes;
        this.enableUserAiKey = enableUserAiKey;
        this.defaultAiQuotaUnits = defaultAiQuotaUnits;
        this.defaultAiProviderCode = defaultAiProviderCode;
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

package com.lianpayhub.web.admin;

import jakarta.validation.constraints.NotBlank;

public class UpdatePaymentChannelConfigRequest {
    @NotBlank
    private String providerCode;
    private String merchantId;
    private String channelAppId;
    private String notifyUrl;
    private String configJson;
    private String credentialJson;
    private boolean mergeCredentials;

    public String providerCode() { return providerCode; }
    public String merchantId() { return merchantId; }
    public String channelAppId() { return channelAppId; }
    public String notifyUrl() { return notifyUrl; }
    public String configJson() { return configJson; }
    public String credentialJson() { return credentialJson; }
    public boolean mergeCredentials() { return mergeCredentials; }
}

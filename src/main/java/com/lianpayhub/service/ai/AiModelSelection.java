package com.lianpayhub.service.ai;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "当前 APP 的 AI 模型选择；用户首选优先于 APP 默认")
public class AiModelSelection {
    private final String defaultModel;
    private final Long defaultPlatformId;
    private final String preferredModel;
    private final Long preferredPlatformId;
    private final String selectedModel;
    private final Long platformId;
    private final String providerCode;

    public AiModelSelection(String defaultModel, Long defaultPlatformId, String preferredModel,
                            Long preferredPlatformId, String selectedModel, Long platformId, String providerCode) {
        this.defaultModel = defaultModel;
        this.defaultPlatformId = defaultPlatformId;
        this.preferredModel = preferredModel;
        this.preferredPlatformId = preferredPlatformId;
        this.selectedModel = selectedModel;
        this.platformId = platformId;
        this.providerCode = providerCode;
    }

    public String getDefaultModel() { return defaultModel; }
    public Long getDefaultPlatformId() { return defaultPlatformId; }
    public String getPreferredModel() { return preferredModel; }
    public Long getPreferredPlatformId() { return preferredPlatformId; }
    public String getSelectedModel() { return selectedModel; }
    public Long getPlatformId() { return platformId; }
    public String getProviderCode() { return providerCode; }
}

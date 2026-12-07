package com.lianpayhub.service.ai;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "当前 APP 的 AI 模型选择；用户首选优先于 APP 默认")
public class AiModelSelection {
    private final java.util.Map<String, DefaultModel> defaultModels;
    private final String preferredModel;
    private final Long preferredPlatformId;
    private final String selectedModel;
    private final Long platformId;
    private final String providerCode;

    public AiModelSelection(java.util.Map<String, DefaultModel> defaultModels, String preferredModel,
                            Long preferredPlatformId, String selectedModel, Long platformId, String providerCode) {
        this.defaultModels = defaultModels;
        this.preferredModel = preferredModel;
        this.preferredPlatformId = preferredPlatformId;
        this.selectedModel = selectedModel;
        this.platformId = platformId;
        this.providerCode = providerCode;
    }

    public java.util.Map<String, DefaultModel> getDefaultModels() { return defaultModels; }
    public String getPreferredModel() { return preferredModel; }
    public Long getPreferredPlatformId() { return preferredPlatformId; }
    public String getSelectedModel() { return selectedModel; }
    public Long getPlatformId() { return platformId; }
    public String getProviderCode() { return providerCode; }

    public static class DefaultModel {
        private final Long platformId;
        private final String model;

        public DefaultModel(@com.fasterxml.jackson.annotation.JsonProperty("platformId") Long platformId,
                            @com.fasterxml.jackson.annotation.JsonProperty("model") String model) {
            this.platformId = platformId;
            this.model = model;
        }

        public Long getPlatformId() { return platformId; }
        public String getModel() { return model; }
    }
}

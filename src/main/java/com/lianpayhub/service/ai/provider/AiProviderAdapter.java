package com.lianpayhub.service.ai.provider;

import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.service.ai.AiChatResult;

public interface AiProviderAdapter {
    String providerCode();
    boolean supports(String providerCode);
    AiChatResult chat(AiProviderConfig providerConfig, String apiKey, String model, String message, boolean stream, String imageUrl);

    default AiChatResult chat(AiProviderConfig config, String apiKey, String model,
                              com.lianpayhub.web.api.AiChatRequest request) {
        throw new com.lianpayhub.common.error.BusinessException(
                com.lianpayhub.common.error.ErrorCode.AI_MODEL_UNAVAILABLE, "当前平台不支持所请求的聊天参数");
    }

    default AiChatResult chat(AiProviderConfig config, String apiKey, String model,
                              com.lianpayhub.web.api.AiChatRequest request, String requestId) {
        return chat(config, apiKey, model, request);
    }
}

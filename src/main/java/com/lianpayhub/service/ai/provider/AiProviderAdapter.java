package com.lianpayhub.service.ai.provider;

import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.service.ai.AiChatResult;

public interface AiProviderAdapter {
    String providerCode();
    boolean supports(String providerCode);
    AiChatResult chat(AiProviderConfig providerConfig, String apiKey, String model, String message, boolean stream, String imageUrl);
}

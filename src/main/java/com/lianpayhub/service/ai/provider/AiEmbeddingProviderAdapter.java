package com.lianpayhub.service.ai.provider;

import com.lianpayhub.domain.ai.AiProviderConfig;
import java.util.Map;

public interface AiEmbeddingProviderAdapter {
    boolean supports(String providerCode);
    Map<String, Object> embed(Long userId, String appId, AiProviderConfig platform,
                              Map<String, Object> parameters, String requestId);
}

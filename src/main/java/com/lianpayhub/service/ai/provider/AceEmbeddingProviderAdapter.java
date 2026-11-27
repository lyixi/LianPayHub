package com.lianpayhub.service.ai.provider;

import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.service.ai.AceDataService;
import com.lianpayhub.service.ai.AiPointService;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class AceEmbeddingProviderAdapter implements AiEmbeddingProviderAdapter {
    private final AceDataService ace;
    private final AiPointService points;

    public AceEmbeddingProviderAdapter(AceDataService ace, AiPointService points) {
        this.ace = ace; this.points = points;
    }

    @Override public boolean supports(String code) { return "acedata".equalsIgnoreCase(code); }

    @Override
    public Map<String, Object> embed(Long userId, String appId, AiProviderConfig platform,
                                     Map<String, Object> parameters, String requestId) {
        Object result = points.executeAce(userId, appId, platform, "openai-embeddings", parameters, requestId,
                () -> ace.invoke(platform, "openai-embeddings", parameters, null));
        if (!(result instanceof Map)) throw new com.lianpayhub.common.error.BusinessException(
                com.lianpayhub.common.error.ErrorCode.SERVER_ERROR, "向量响应格式错误");
        return (Map<String, Object>) result;
    }
}

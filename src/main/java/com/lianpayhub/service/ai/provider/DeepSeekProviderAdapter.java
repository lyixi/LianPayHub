package com.lianpayhub.service.ai.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.service.ai.AiChatResult;
import com.lianpayhub.web.api.AiChatRequest;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class DeepSeekProviderAdapter extends OpenAiCompatibleProviderAdapter {
    public DeepSeekProviderAdapter(ObjectMapper mapper) { super(mapper); }
    @Override public String providerCode() { return "deepseek"; }
    @Override public boolean supports(String code) { return "deepseek".equalsIgnoreCase(code); }

    @Override
    public AiChatResult chat(AiProviderConfig config, String apiKey, String model, AiChatRequest request) {
        return chat(config, apiKey, model, request, null);
    }

    @Override
    public AiChatResult chat(AiProviderConfig config, String apiKey, String model, AiChatRequest request,
                             String requestId) {
        AiChatRequest.ResponseFormat format = request.getResponseFormat();
        if (format != null && !"json_object".equals(format.type))
            throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "DeepSeek 仅支持 json_object 输出模式");
        if (request.imageUrl() != null || (request.getMessages() != null
                && request.getMessages().stream().anyMatch(message -> "developer".equals(message.role))))
            throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "DeepSeek 聊天支持 system、user 和 assistant 文本消息");

        List<?> messages = request.getMessages();
        if (messages == null) {
            Map<String, Object> message = new LinkedHashMap<>();
            message.put("role", "user");
            message.put("content", request.message());
            messages = Collections.singletonList(message);
        }
        Map<String, Object> body = chatBody(model, messages);
        if (request.getMaxCompletionTokens() != null) body.put("max_tokens", request.getMaxCompletionTokens());
        if (format != null) {
            body.put("response_format", Collections.singletonMap("type", format.type));
            // DeepSeek counts reasoning and visible JSON against the same output token limit.
            body.put("thinking", Collections.singletonMap("type", "disabled"));
        }
        return complete(config, apiKey, model, request.stream(), body, format != null, requestId);
    }
}

package com.lianpayhub.service.ai.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.service.ai.AiChatOutputException;
import com.lianpayhub.service.ai.AiChatOutputException.Reason;
import com.lianpayhub.service.ai.AiChatResult;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Component
public class OpenAiCompatibleProviderAdapter implements AiProviderAdapter {
    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleProviderAdapter.class);
    private final RestTemplate client;
    private final ObjectMapper mapper;

    public OpenAiCompatibleProviderAdapter(ObjectMapper mapper) {
        this.mapper = mapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(60000);
        this.client = new RestTemplate(factory);
    }

    @Override public String providerCode() { return "compatible"; }
    @Override public boolean supports(String code) { return "compatible".equalsIgnoreCase(code); }

    @Override
    public AiChatResult chat(AiProviderConfig config, String apiKey, String model,
                             String message, boolean stream, String imageUrl) {
        Map<String, Object> userMessage = new LinkedHashMap<String, Object>();
        userMessage.put("role", "user");
        if (imageUrl == null || imageUrl.trim().isEmpty()) {
            userMessage.put("content", message);
        } else {
            List<Object> parts = new ArrayList<Object>();
            Map<String, Object> text = new LinkedHashMap<String, Object>();
            text.put("type", "text"); text.put("text", message); parts.add(text);
            Map<String, Object> image = new LinkedHashMap<String, Object>();
            image.put("type", "image_url");
            image.put("image_url", Collections.singletonMap("url", imageUrl.trim()));
            parts.add(image);
            userMessage.put("content", parts);
        }
        return complete(config, apiKey, model, stream, chatBody(model, Collections.singletonList(userMessage)), false, null);
    }

    protected Map<String, Object> chatBody(String model, List<?> messages) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("stream", false);
        body.put("messages", messages);
        return body;
    }

    protected AiChatResult complete(AiProviderConfig config, String apiKey, String model, boolean stream,
                                    Map<String, Object> body, boolean jsonObject, String requestId) {
        if (apiKey == null || apiKey.trim().isEmpty())
            throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "AI 平台未配置 API Key");
        if (config.getBaseUrl() == null || config.getBaseUrl().trim().isEmpty())
            throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "AI 平台未配置 Base URL");
        if (stream) throw new BusinessException(ErrorCode.BAD_REQUEST, "统一聊天接口暂不支持流式返回");
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(apiKey.trim());
        try {
            String baseUrl = config.getBaseUrl().trim().replaceAll("/+$", "");
            ResponseEntity<String> response = client.exchange(baseUrl + "/chat/completions", HttpMethod.POST,
                    new HttpEntity<Map<String, Object>>(body, headers), String.class);
            JsonNode root = mapper.readTree(response.getBody());
            JsonNode choice = root.path("choices").path(0);
            JsonNode message = choice.path("message");
            JsonNode content = message.path("content");
            if (jsonObject) validateJsonCompletion(config, body, root, choice, message, content, requestId);
            if (!content.isTextual()) throw new BusinessException(ErrorCode.SERVER_ERROR, "上游没有返回文本回复");
            Map<String, Object> usage = root.path("usage").isObject()
                    ? mapper.convertValue(root.path("usage"), Map.class) : Collections.<String, Object>emptyMap();
            return new AiChatResult(providerCode(), model, false, content.asText(), root.path("id").asText(null), usage);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.SERVER_ERROR, "AI 平台调用失败");
        }
    }

    private void validateJsonCompletion(AiProviderConfig config, Map<String, Object> body, JsonNode root,
                                        JsonNode choice, JsonNode message, JsonNode content, String requestId) {
        String finish = choice.path("finish_reason").asText("");
        String text = content.isTextual() ? content.textValue() : null;
        boolean jsonObject = ChatJsonOutput.isObject(mapper, text);
        Reason reason = jsonFailure(choice, message, content, text, finish, jsonObject);
        JsonNode usage = root.path("usage");
        String upstreamId = root.path("id").asText("");
        log.info("AI JSON completion requestId={} platformId={} upstreamId={} maxTokens={} finishReason={} "
                        + "promptTokens={} completionTokens={} reasoningTokens={} contentChars={} reasoningChars={} "
                        + "jsonObject={} result={}",
                requestId, config.getId(), upstreamId.matches("[a-zA-Z0-9_-]{1,128}") ? upstreamId : null,
                body.get("max_tokens"),
                Arrays.asList("stop", "length", "content_filter", "tool_calls", "insufficient_system_resource")
                        .contains(finish) ? finish : "other",
                tokenCount(usage.path("prompt_tokens")), tokenCount(usage.path("completion_tokens")),
                tokenCount(usage.path("completion_tokens_details").path("reasoning_tokens")),
                text == null ? 0 : text.length(), message.path("reasoning_content").asText("").length(),
                jsonObject, reason == null ? "OK" : reason);
        if (reason != null) throw new AiChatOutputException(reason, requestId);
    }

    private static Reason jsonFailure(JsonNode choice, JsonNode message, JsonNode content, String text,
                                      String finish, boolean jsonObject) {
        if ("length".equals(finish)) return Reason.OUTPUT_TRUNCATED;
        if ("content_filter".equals(finish) || message.hasNonNull("refusal")) return Reason.OUTPUT_REFUSED;
        if (!"stop".equals(finish) || !choice.isObject() || !message.isObject()
                || (!content.isMissingNode() && !content.isNull() && !content.isTextual()))
            return Reason.UNEXPECTED_RESPONSE;
        if (text == null || text.trim().isEmpty()) return Reason.EMPTY_CONTENT;
        return jsonObject ? null : Reason.INVALID_JSON;
    }

    private static Long tokenCount(JsonNode node) {
        return node.isIntegralNumber() && node.canConvertToLong() ? node.longValue() : null;
    }
}

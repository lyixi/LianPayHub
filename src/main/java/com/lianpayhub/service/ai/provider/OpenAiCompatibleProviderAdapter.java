package com.lianpayhub.service.ai.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.service.ai.AiChatResult;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
        if (apiKey == null || apiKey.trim().isEmpty())
            throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "AI 平台未配置 API Key");
        if (config.getBaseUrl() == null || config.getBaseUrl().trim().isEmpty())
            throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "AI 平台未配置 Base URL");
        if (stream) throw new BusinessException(ErrorCode.BAD_REQUEST, "统一聊天接口暂不支持流式返回");
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(apiKey.trim());
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("model", model);
        body.put("stream", false);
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
        body.put("messages", Collections.singletonList(userMessage));
        try {
            String baseUrl = config.getBaseUrl().trim().replaceAll("/+$", "");
            ResponseEntity<String> response = client.exchange(baseUrl + "/chat/completions", HttpMethod.POST,
                    new HttpEntity<Map<String, Object>>(body, headers), String.class);
            JsonNode root = mapper.readTree(response.getBody());
            JsonNode choice = root.path("choices").path(0).path("message").path("content");
            if (!choice.isTextual()) throw new BusinessException(ErrorCode.SERVER_ERROR, "上游没有返回文本回复");
            Map<String, Object> usage = root.path("usage").isObject()
                    ? mapper.convertValue(root.path("usage"), Map.class) : Collections.<String, Object>emptyMap();
            return new AiChatResult(providerCode(), model, false, choice.asText(), root.path("id").asText(null), usage);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.SERVER_ERROR, "AI 平台调用失败");
        }
    }
}

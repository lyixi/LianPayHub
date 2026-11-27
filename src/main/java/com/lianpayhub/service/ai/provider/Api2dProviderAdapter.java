package com.lianpayhub.service.ai.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.service.ai.AiChatResult;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Component
public class Api2dProviderAdapter implements AiProviderAdapter {
    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public String providerCode() { return "api2d"; }

    @Override
    public boolean supports(String providerCode) { return "api2d".equalsIgnoreCase(providerCode); }

    @Override
    public AiChatResult chat(AiProviderConfig providerConfig, String apiKey, String model, String message, boolean stream, String imageUrl) {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "后台 API2D 平台未配置模型 API Key");
        }
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(apiKey.trim());
            Map<String, Object> body = new LinkedHashMap<String, Object>();
            body.put("model", model);
            body.put("stream", false);
            java.util.List<Object> messages = new java.util.ArrayList<Object>();
            if (imageUrl != null && !imageUrl.trim().isEmpty()) {
                Map<String, Object> msg = new LinkedHashMap<String, Object>();
                msg.put("role", "user");
                java.util.List<Object> content = new java.util.ArrayList<Object>();
                Map<String, Object> text = new LinkedHashMap<String, Object>();
                text.put("type", "text"); text.put("text", message); content.add(text);
                Map<String, Object> image = new LinkedHashMap<String, Object>();
                image.put("type", "image_url"); image.put("image_url", java.util.Collections.singletonMap("url", imageUrl)); content.add(image);
                msg.put("content", content); messages.add(msg);
            } else {
                Map<String, Object> msg = new LinkedHashMap<String, Object>(); msg.put("role", "user"); msg.put("content", message); messages.add(msg);
            }
            body.put("messages", messages);
            ResponseEntity<String> response = restTemplate.exchange(providerConfig.getBaseUrl() + "/chat/completions", HttpMethod.POST, new HttpEntity<Map<String, Object>>(body, headers), String.class);
            JsonNode root = objectMapper.readTree(response.getBody());
            String content = root.path("choices").path(0).path("message").path("content").asText("");
            Map<String, Object> usage = root.path("usage").isObject()
                    ? objectMapper.convertValue(root.path("usage"), Map.class) : java.util.Collections.<String, Object>emptyMap();
            return new AiChatResult("api2d", model, false, content, root.path("id").asText(null), usage);
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.SERVER_ERROR, "API2D 调用失败: " + ex.getMessage());
        }
    }

}

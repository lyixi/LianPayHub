package com.lianpayhub.service.ai.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.service.ai.AiPointService;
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
public class CompatibleEmbeddingProviderAdapter implements AiEmbeddingProviderAdapter {
    private final AiPointService points;
    private final ObjectMapper mapper;
    private final RestTemplate client;

    public CompatibleEmbeddingProviderAdapter(AiPointService points, ObjectMapper mapper) {
        this.points = points; this.mapper = mapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(60000);
        this.client = new RestTemplate(factory);
    }

    @Override public boolean supports(String code) { return "compatible".equalsIgnoreCase(code); }

    @Override
    public Map<String, Object> embed(Long userId, String appId, AiProviderConfig platform,
                                     Map<String, Object> parameters, String requestId) {
        return points.executeTokenPricedEmbedding(userId, appId, platform, String.valueOf(parameters.get("model")),
                parameters.get("input"), requestId, () -> invoke(platform, parameters));
    }

    private Map<String, Object> invoke(AiProviderConfig platform, Map<String, Object> parameters) {
        try {
            JsonNode credential = mapper.readTree(platform.getCredentialJson() == null ? "{}" : platform.getCredentialJson());
            String key = credential.path("apiKey").asText("").trim();
            if (key.isEmpty()) throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "向量平台未配置 API Key");
            HttpHeaders headers = new HttpHeaders();
            headers.setBearerAuth(key);
            headers.setContentType(MediaType.APPLICATION_JSON);
            String url = platform.getBaseUrl().trim().replaceAll("/+$", "") + "/embeddings";
            ResponseEntity<Map> response = client.exchange(url, HttpMethod.POST,
                    new HttpEntity<Map<String, Object>>(parameters, headers), Map.class);
            if (response.getBody() == null) throw new BusinessException(ErrorCode.SERVER_ERROR, "向量平台响应为空");
            return response.getBody();
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.SERVER_ERROR, "向量平台调用失败");
        }
    }
}

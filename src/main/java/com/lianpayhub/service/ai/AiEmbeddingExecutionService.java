package com.lianpayhub.service.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.AiChatRequestRecord;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.domain.ai.AppAiProviderSetting;
import com.lianpayhub.repository.AiChatRequestRepository;
import com.lianpayhub.service.ai.provider.AiEmbeddingProviderAdapter;
import com.lianpayhub.web.api.AiEmbeddingRequest;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiEmbeddingExecutionService {
    private final AiModelSelectionService selection;
    private final AiModelCatalogService catalog;
    private final List<AiEmbeddingProviderAdapter> adapters;
    private final AiPointService points;
    private final AiChatRequestRepository records;
    private final ObjectMapper mapper;

    public AiEmbeddingExecutionService(AiModelSelectionService selection, AiModelCatalogService catalog,
                                       List<AiEmbeddingProviderAdapter> adapters, AiPointService points,
                                       AiChatRequestRepository records, ObjectMapper mapper) {
        this.selection = selection; this.catalog = catalog; this.adapters = adapters;
        this.points = points; this.records = records; this.mapper = mapper;
    }

    @Transactional
    public AiEmbeddingResult execute(Long userId, String requestId, AiEmbeddingRequest request) {
        AiChatRequestRecord record = records.findByUserIdAndAppIdAndRequestId(userId, request.getAppId(), requestId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "AI 请求不存在"));
        AppAiProviderSetting setting = selectSetting(request);
        AiProviderConfig platform = selection.platform(setting);
        AiEmbeddingProviderAdapter adapter = adapter(platform == null ? null : platform.getProviderCode());
        if (platform == null || adapter == null)
            throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "该平台暂不支持向量模型");
        Map<String, Object> parameters = new LinkedHashMap<String, Object>();
        parameters.put("model", request.getModel().trim());
        parameters.put("input", request.getInput());
        if (request.getDimensions() != null) parameters.put("dimensions", request.getDimensions());
        if (request.getEncodingFormat() != null) parameters.put("encoding_format", request.getEncodingFormat());
        AiEmbeddingResult result = normalize(adapter.embed(userId, request.getAppId(), platform, parameters, requestId),
                request, requestId, platform, userId);
        try { record.succeed(mapper.writeValueAsString(result)); }
        catch (JsonProcessingException ex) { throw new BusinessException(ErrorCode.SERVER_ERROR, "向量响应保存失败"); }
        return result;
    }

    private AppAiProviderSetting selectSetting(AiEmbeddingRequest request) {
        String appId = request.getAppId();
        if (request.getPlatformId() != null) {
            AppAiProviderSetting setting = selection.requireSetting(appId, null, request.getPlatformId());
            if (!available(appId, request.getModel(), request.getPlatformId()))
                throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "该平台没有可计费的向量模型");
            return setting;
        }
        AppAiProviderSetting fallback = selection.requireSetting(appId, null, null);
        AiProviderConfig fallbackPlatform = selection.platform(fallback);
        if (fallbackPlatform != null && available(appId, request.getModel(), fallbackPlatform.getId())) return fallback;
        for (Map<String, Object> item : catalog.list(appId, null, null)) {
            if (modelMatches(item, request.getModel()) && item.get("platformId") instanceof Number)
                return selection.requireSetting(appId, null, ((Number) item.get("platformId")).longValue());
        }
        throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "APP 未启用该向量模型");
    }

    private boolean available(String appId, String model, Long platformId) {
        if (platformId == null) return false;
        for (Map<String, Object> item : catalog.list(appId, null, platformId))
            if (modelMatches(item, model)) return true;
        return false;
    }

    private boolean modelMatches(Map<String, Object> item, String model) {
        return model.trim().equals(item.get("id"))
                && "embedding".equalsIgnoreCase(String.valueOf(item.get("type")))
                && item.get("pricing") instanceof Map
                && Boolean.TRUE.equals(((Map<?, ?>) item.get("pricing")).get("available"))
                && adapter(String.valueOf(item.get("provider"))) != null;
    }

    private AiEmbeddingProviderAdapter adapter(String code) {
        for (AiEmbeddingProviderAdapter candidate : adapters)
            if (candidate.supports(code)) return candidate;
        return null;
    }

    private AiEmbeddingResult normalize(Map<String, Object> raw, AiEmbeddingRequest request, String requestId,
                                        AiProviderConfig platform, Long userId) {
        if (raw == null) throw new BusinessException(ErrorCode.SERVER_ERROR, "向量响应为空");
        JsonNode root = mapper.valueToTree(raw);
        JsonNode rows = root.path("data");
        int count = request.getInput() instanceof List ? ((List<?>) request.getInput()).size() : 1;
        if (!rows.isArray() || rows.size() != count)
            throw new BusinessException(ErrorCode.SERVER_ERROR, "向量响应数量与输入不一致");
        List<AiEmbeddingResult.Vector> data = new ArrayList<AiEmbeddingResult.Vector>();
        Set<Integer> indexes = new HashSet<Integer>();
        for (int offset = 0; offset < rows.size(); offset++) {
            JsonNode row = rows.get(offset);
            int index = row.path("index").isIntegralNumber() ? row.path("index").asInt() : offset;
            JsonNode value = row.path("embedding");
            if (index < 0 || index >= count || !indexes.add(index) || !validEmbedding(value))
                throw new BusinessException(ErrorCode.SERVER_ERROR, "向量响应格式错误");
            data.add(new AiEmbeddingResult.Vector(index,
                    value.isTextual() ? value.asText() : mapper.convertValue(value, List.class)));
        }
        data.sort(Comparator.comparingInt(AiEmbeddingResult.Vector::getIndex));
        JsonNode usage = root.path("usage");
        long inputTokens = usage.path("prompt_tokens").asLong(usage.path("input_tokens").asLong(-1));
        if (inputTokens < 0) throw new BusinessException(ErrorCode.SERVER_ERROR, "向量响应缺少输入 token 用量");
        long totalTokens = usage.path("total_tokens").asLong(inputTokens);
        JsonNode charged = root.path("_billing");
        BigDecimal remaining = charged.path("pointsRemaining").isNumber()
                ? charged.path("pointsRemaining").decimalValue() : points.balance(userId);
        AiEmbeddingResult.Billing billing = new AiEmbeddingResult.Billing("AI_POINT",
                charged.path("pointsCharged").isNumber() ? charged.path("pointsCharged").decimalValue() : BigDecimal.ZERO,
                remaining,
                decimal(charged, "aceCredits"), decimal(charged, "multiplier"));
        return new AiEmbeddingResult("list", data, request.getModel().trim(),
                new AiEmbeddingResult.Usage(inputTokens, totalTokens), requestId, platform.getId(),
                platform.getProviderCode(), billing);
    }

    private boolean validEmbedding(JsonNode value) {
        if (value.isTextual()) return !value.asText().isEmpty();
        if (!value.isArray() || value.isEmpty()) return false;
        for (JsonNode component : value) if (!component.isNumber()) return false;
        return true;
    }

    private BigDecimal decimal(JsonNode node, String field) {
        return node.path(field).isNumber() ? node.path(field).decimalValue() : null;
    }
}

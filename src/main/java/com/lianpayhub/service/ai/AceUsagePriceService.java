package com.lianpayhub.service.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.AceModelPrice;
import com.lianpayhub.domain.ai.AiPointAmount;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.repository.AceModelPriceRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class AceUsagePriceService {
    private static final BigDecimal MILLION = new BigDecimal("1000000");
    private final AceModelPriceRepository prices;
    private final ObjectMapper mapper;
    private final AceDataService aceDataService;

    public AceUsagePriceService(AceModelPriceRepository prices, ObjectMapper mapper, AceDataService aceDataService) {
        this.prices = prices;
        this.mapper = mapper;
        this.aceDataService = aceDataService;
    }

    public Quote quote(AiProviderConfig platform, String operationId, Map<String, Object> parameters, Object result) {
        if (isLookup(operationId)) return new Quote(null, AiPointAmount.ZERO, null, null);
        String requestedModel = text(parameters, "model");
        String modelName = requestedModel == null ? documentedModel(operationId) : requestedModel;
        if (modelName == null) modelName = defaultModel(platform);
        String modality = expectedModality(operationId);
        AceModelPrice model = findModel(modelName, modality);
        if (model == null) throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "ACE 价格目录中找不到模型价格：" + (modelName == null ? "未指定模型" : modelName));
        JsonNode pricing;
        try { pricing = mapper.readTree(model.getPricingJson()); }
        catch (Exception ex) { throw new BusinessException(ErrorCode.SERVER_ERROR, "ACE 模型价格数据无法解析"); }
        BigDecimal credits;
        String kind = pricing.path("kind").asText("");
        if ("tokens".equals(kind)) {
            boolean embedding = "embedding".equalsIgnoreCase(modality);
            long[] usage = usageTokens(result, parameters, embedding);
            BigDecimal inputRate = decimal(pricing, "input_credits");
            BigDecimal outputRate = embedding ? BigDecimal.ZERO : decimal(pricing, "output_credits");
            if (inputRate == null || outputRate == null)
                throw new BusinessException(ErrorCode.BAD_REQUEST, "ACE 模型价格缺少输入或输出 token 单价");
            credits = inputRate.multiply(BigDecimal.valueOf(usage[0]))
                    .add(outputRate.multiply(BigDecimal.valueOf(usage[1]))).divide(MILLION, 12, RoundingMode.HALF_UP);
        } else if ("unit".equals(kind) || "metered".equals(kind)) {
            BigDecimal rate = decimal(pricing, "min_credits");
            BigDecimal upper = decimal(pricing, "max_credits");
            if (rate == null || upper == null || rate.compareTo(upper) != 0
                    || "metered".equals(kind) || pricing.path("estimated").asBoolean(false)
                    || pricing.path("usage_metered").asBoolean(false))
                throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "ACE 仅提供估算或区间价格，无法确定该请求的实际点数");
            credits = rate.multiply(unitCount(model.getUnit(), parameters));
        } else {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "ACE 尚未公布该模型的可计费价格");
        }
        BigDecimal multiplier = multiplier(platform);
        BigDecimal points = AiPointAmount.charge(credits.multiply(multiplier));
        return new Quote(credits, points, model.getModelName(), multiplier);
    }

    private AceModelPrice findModel(String requested, String expectedModality) {
        if (requested == null || requested.trim().isEmpty()) return null;
        String model = requested.trim();
        return prices.findByActiveTrueOrderByModalityAscModelNameAsc().stream()
                .filter(p -> expectedModality == null || expectedModality.equalsIgnoreCase(p.getModality()))
                .filter(p -> model.equalsIgnoreCase(p.getModelName()) || p.getModelKey().toLowerCase(Locale.ROOT).endsWith(":" + model.toLowerCase(Locale.ROOT)))
                .findFirst().orElse(null);
    }

    @SuppressWarnings("unchecked")
    private String documentedModel(String operationId) {
        return aceDataService.operations().stream().filter(operationId::equals)
                .map(operation -> {
                    Object schemaValue = operation.get("schema");
                    if (!(schemaValue instanceof Map)) return null;
                    Object propertiesValue = ((Map<String, Object>) schemaValue).get("properties");
                    if (!(propertiesValue instanceof Map)) return null;
                    Object modelValue = ((Map<String, Object>) propertiesValue).get("model");
                    return modelValue instanceof Map ? string(((Map<String, Object>) modelValue).get("default")) : null;
                }).filter(value -> value != null && !value.trim().isEmpty()).findFirst().orElse(null);
    }

    private String expectedModality(String operationId) {
        String id = operationId == null ? "" : operationId.toLowerCase(Locale.ROOT);
        if (id.contains("video")) return "video";
        if (id.contains("image")) return "image";
        if (id.contains("embedding")) return "embedding";
        if (id.contains("audio") || id.contains("music") || id.contains("voice") || id.contains("tts") ||
                id.contains("speech") || id.contains("suno") || id.contains("fish") || id.contains("producer")) return "audio";
        if (id.contains("chat") || id.contains("response")) return "chat";
        return null;
    }

    private String string(Object value) { return value == null ? null : String.valueOf(value); }

    private long[] usageTokens(Object result, Map<String, Object> parameters, boolean inputOnly) {
        JsonNode root = mapper.valueToTree(result);
        JsonNode usage = root.path("usage");
        if (usage.isMissingNode() && root.path("data").isObject()) usage = root.path("data").path("usage");
        if (inputOnly && result != null && !usage.path("prompt_tokens").canConvertToLong()
                && !usage.path("input_tokens").canConvertToLong()
                && !usage.path("inputTokens").canConvertToLong())
            throw new BusinessException(ErrorCode.SERVER_ERROR, "ACE 向量响应缺少输入 token 用量，无法可靠结算");
        long input = Math.max(0, firstLong(usage, "prompt_tokens", "input_tokens", "inputTokens"));
        long output = inputOnly ? 0 : Math.max(0, firstLong(usage, "completion_tokens", "output_tokens", "outputTokens"));
        if (input == 0) input = Math.max(1, approximateTokens(parameters));
        if (!inputOnly && output == 0)
            output = result == null ? Math.max(0, maxOutputTokens(parameters)) : approximateTokens(result);
        return new long[] { input, output };
    }

    private long approximateTokens(Object value) {
        if (value == null) return 0;
        if (value instanceof String) return (((String) value).length() + 3L) / 4L;
        if (value instanceof Map) {
            long total = 0;
            for (Object item : ((Map<?, ?>) value).values()) total += approximateTokens(item);
            return total;
        }
        if (value instanceof Iterable) {
            long total = 0;
            for (Object item : (Iterable<?>) value) total += approximateTokens(item);
            return total;
        }
        return 0;
    }

    private long firstLong(JsonNode node, String... fields) {
        for (String field : fields) if (node.path(field).canConvertToLong()) return node.path(field).asLong();
        return 0;
    }

    private long maxOutputTokens(Map<String, Object> parameters) {
        for (String key : new String[] {"max_completion_tokens", "max_tokens", "max_output_tokens"}) {
            Object value = parameters == null ? null : parameters.get(key);
            if (value instanceof Number && ((Number) value).longValue() > 0) return ((Number) value).longValue();
        }
        return 4096;
    }

    private BigDecimal unitCount(String unit, Map<String, Object> parameters) {
        String normalized = unit == null ? "" : unit.toLowerCase(Locale.ROOT);
        if (normalized.contains("second")) return requiredPositiveParameter(parameters, "duration", "duration_seconds", "seconds");
        if (normalized.contains("image")) return positiveParameter(parameters, "n", "count", "num_images");
        if (normalized.contains("1m bytes") || normalized.contains("1m characters"))
            throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "ACE 按字节或字符计费的模型缺少可核验用量");
        return BigDecimal.ONE;
    }

    private BigDecimal requiredPositiveParameter(Map<String, Object> params, String... names) {
        if (params != null) for (String name : names) {
            Object value = params.get(name);
            if (value == null) continue;
            try {
                BigDecimal number = new BigDecimal(value.toString());
                if (number.signum() > 0) return number;
            } catch (NumberFormatException ignored) { }
        }
        throw new BusinessException(ErrorCode.BAD_REQUEST, "按秒计费的模型必须指定有效时长");
    }

    private BigDecimal positiveParameter(Map<String, Object> params, String... names) {
        for (String name : names) {
            Object value = params == null ? null : params.get(name);
            if (value instanceof Number && ((Number) value).doubleValue() > 0) return new BigDecimal(value.toString());
            if (value instanceof String) try {
                BigDecimal number = new BigDecimal((String) value);
                if (number.signum() > 0) return number;
            } catch (NumberFormatException ignored) { }
        }
        return BigDecimal.ONE;
    }

    private BigDecimal multiplier(AiProviderConfig platform) {
        try {
            JsonNode value = mapper.readTree(platform.getConfigJson() == null ? "{}" : platform.getConfigJson())
                    .path("acePointPricing").path("creditToPoints");
            BigDecimal multiplier = value.isNumber() ? value.decimalValue() : BigDecimal.ONE;
            if (multiplier.signum() <= 0) throw new BusinessException(ErrorCode.BAD_REQUEST, "ACE 点数倍率必须大于 0");
            return multiplier;
        } catch (java.io.IOException ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "ACE 平台计费配置格式错误");
        }
    }

    private String defaultModel(AiProviderConfig platform) {
        try { return mapper.readTree(platform.getConfigJson() == null ? "{}" : platform.getConfigJson()).path("defaultModel").asText(null); }
        catch (java.io.IOException ex) { return null; }
    }

    private String text(Map<String, Object> params, String name) {
        Object value = params == null ? null : params.get(name);
        return value == null ? null : String.valueOf(value);
    }

    private BigDecimal decimal(JsonNode node, String field) {
        return node.path(field).isNumber() ? node.path(field).decimalValue() : null;
    }

    private boolean isLookup(String operation) {
        String id = operation == null ? "" : operation.toLowerCase(Locale.ROOT);
        return id.contains("tasks") || id.contains("query") || id.contains("retrieve") ||
                id.contains("list") || id.contains("upload") || id.contains("model-query");
    }

    public static final class Quote {
        private final BigDecimal aceCredits;
        private final BigDecimal points;
        private final String modelName;
        private final BigDecimal multiplier;
        Quote(BigDecimal aceCredits, BigDecimal points, String modelName, BigDecimal multiplier) {
            this.aceCredits = aceCredits; this.points = points; this.modelName = modelName; this.multiplier = multiplier;
        }
        public BigDecimal getAceCredits() { return aceCredits; }
        public BigDecimal getPoints() { return points; }
        public String getModelName() { return modelName; }
        public BigDecimal getMultiplier() { return multiplier; }
    }
}

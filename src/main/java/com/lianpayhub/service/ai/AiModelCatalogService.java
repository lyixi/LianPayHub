package com.lianpayhub.service.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.AceModelPrice;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.domain.ai.AppAiProviderSetting;
import com.lianpayhub.repository.AceModelPriceRepository;
import com.lianpayhub.repository.AiProviderConfigRepository;
import com.lianpayhub.repository.AppAiProviderSettingRepository;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;
import org.springframework.http.client.SimpleClientHttpRequestFactory;

@Service
public class AiModelCatalogService {
    private final AppAiProviderSettingRepository settings;
    private final AiProviderConfigRepository platforms;
    private final AceModelPriceRepository acePrices;
    private final ObjectMapper mapper;
    private final RestTemplate client;
    private final ConcurrentMap<Long, CachedModels> modelCache = new ConcurrentHashMap<Long, CachedModels>();

    public AiModelCatalogService(AppAiProviderSettingRepository settings, AiProviderConfigRepository platforms,
                                 AceModelPriceRepository acePrices, ObjectMapper mapper) {
        this.settings = settings;
        this.platforms = platforms;
        this.acePrices = acePrices;
        this.mapper = mapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(5000);
        this.client = new RestTemplate(factory);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(String appId, String providerCode, Long platformId) {
        return list(appId, providerCode, platformId, null);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(String appId, String providerCode, Long platformId, String type) {
        if (appId == null || appId.trim().isEmpty()) throw new BusinessException(ErrorCode.BAD_REQUEST, "appId 不能为空");
        String selectedType = type == null ? "" : type.trim().toLowerCase(Locale.ROOT);
        if ("text".equals(selectedType)) selectedType = "chat";
        if (!selectedType.isEmpty() && !Arrays.asList("chat", "embedding", "image", "video", "audio", "search", "3d").contains(selectedType))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "不支持的模型类型：" + type);
        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        for (AppAiProviderSetting setting : settings.findByAppIdOrderByIdAsc(appId)) {
            if (!setting.isEnabled()) continue;
            if (providerCode != null && !providerCode.trim().isEmpty() && !providerCode.equalsIgnoreCase(setting.getProviderCode())) continue;
            if (platformId != null && !platformId.equals(setting.getAiProviderConfigId())) continue;
            AiProviderConfig platform = setting.getAiProviderConfigId() == null
                    ? platforms.findFirstByProviderCodeOrderByIdAsc(setting.getProviderCode()).orElse(null)
                    : platforms.findById(setting.getAiProviderConfigId()).orElse(null);
            if (platform == null || !platform.isEnabled()) continue;
            if ("acedata".equalsIgnoreCase(platform.getProviderCode())) appendAce(result, platform);
            else appendConfigured(result, platform);
        }
        if (!selectedType.isEmpty()) {
            final String expectedType = selectedType;
            result.removeIf(item -> !expectedType.equalsIgnoreCase(String.valueOf(item.get("type"))));
        }
        return result;
    }

    private void appendAce(List<Map<String, Object>> result, AiProviderConfig platform) {
        BigDecimal multiplier = multiplier(platform);
        for (AceModelPrice model : acePrices.findByActiveTrueOrderByModalityAscModelNameAsc()) {
            Map<String, Object> item = base(model.getModelName(), model.getModality(), model.getProviderName(), platform);
            item.put("unit", model.getUnit());
            item.put("pricing", pricing(model, multiplier));
            result.add(item);
        }
    }

    private Map<String, Object> pricing(AceModelPrice model, BigDecimal multiplier) {
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("source", "ace_catalog");
        result.put("unit", model.getUnit());
        result.put("kind", model.getPricingKind());
        try {
            JsonNode price = mapper.readTree(model.getPricingJson());
            boolean estimated = price.path("estimated").asBoolean(false);
            boolean usageMetered = price.path("usage_metered").asBoolean(false) || "metered".equals(model.getPricingKind());
            result.put("estimated", estimated);
            result.put("usageMetered", usageMetered);
            if ("tokens".equals(model.getPricingKind())) {
                result.put("priceType", "token_usage");
                result.put("inputAceCreditsPerMillion", number(price, "input_credits"));
                result.put("outputAceCreditsPerMillion", number(price, "output_credits"));
                result.put("inputPointsPerMillion", points(price, "input_credits", multiplier));
                result.put("outputPointsPerMillion", points(price, "output_credits", multiplier));
            } else {
                BigDecimal min = price.path("min_credits").isNumber() ? price.path("min_credits").decimalValue() : null;
                BigDecimal max = price.path("max_credits").isNumber() ? price.path("max_credits").decimalValue() : null;
                result.put("priceType", min == null && max == null ? "unavailable"
                        : estimated || usageMetered ? "estimated"
                        : min != null && max != null && min.compareTo(max) == 0 ? "fixed" : "range");
                result.put("minAceCredits", number(price, "min_credits"));
                result.put("maxAceCredits", number(price, "max_credits"));
                result.put("minPoints", points(price, "min_credits", multiplier));
                result.put("maxPoints", points(price, "max_credits", multiplier));
                // The ACE catalog does not map video resolution or other variants to a rate.
                result.put("variantPricesAvailable", false);
            }
            result.put("creditToPoints", multiplier);
            result.put("available", "tokens".equals(model.getPricingKind())
                    ? price.path("input_credits").isNumber()
                        && ("embedding".equalsIgnoreCase(model.getModality()) || price.path("output_credits").isNumber())
                    : price.path("kind").isTextual() && (price.path("min_credits").isNumber()
                        || price.path("max_credits").isNumber()));
            String unit = model.getUnit() == null ? "" : model.getUnit().toLowerCase(Locale.ROOT);
            result.put("billable", Boolean.TRUE.equals(result.get("available"))
                    && ("tokens".equals(model.getPricingKind())
                        || "fixed".equals(result.get("priceType"))
                            && !unit.contains("1m bytes") && !unit.contains("1m characters")));
        } catch (IOException ex) {
            result.put("available", false);
            result.put("billable", false);
        }
        return result;
    }

    private void appendConfigured(List<Map<String, Object>> result, AiProviderConfig platform) {
        try {
            JsonNode config = mapper.readTree(platform.getConfigJson() == null ? "{}" : platform.getConfigJson());
            List<Map<String, Object>> discovered = discover(platform, config);
            Set<String> embeddingNames = embeddingNames(config);
            if (!discovered.isEmpty()) {
                Set<String> present = new HashSet<String>();
                for (Map<String, Object> discoveredItem : discovered) {
                    Map<String, Object> item = new LinkedHashMap<String, Object>(discoveredItem);
                    String id = String.valueOf(item.get("id"));
                    present.add(id);
                    if (embeddingNames.contains(id)) {
                        item.put("type", "embedding");
                        item.put("pricing", configuredPricing(config, id, true));
                    }
                    result.add(item);
                }
                for (String name : embeddingNames) if (!present.contains(name))
                    appendEmbedding(result, platform, config, name);
                return;
            }
            Set<String> modelNames = new LinkedHashSet<String>();
            JsonNode models = config.path("models");
            if (models.isArray()) for (JsonNode model : models) {
                String name = model.isTextual() ? model.asText() : model.path("id").asText(model.path("name").asText(""));
                if (!name.trim().isEmpty()) modelNames.add(name.trim());
            }
            String defaultModel = config.path("defaultModel").asText("").trim();
            if (!defaultModel.isEmpty()) modelNames.add(defaultModel);
            modelNames.addAll(embeddingNames);
            for (String name : modelNames) {
                boolean embedding = embeddingNames.contains(name);
                Map<String, Object> item = base(name, embedding ? "embedding" : "chat", platform.getDisplayName(), platform);
                item.put("pricing", configuredPricing(config, name, embedding));
                result.add(item);
            }
        } catch (IOException ex) {
            throw new BusinessException(ErrorCode.SERVER_ERROR, "AI 平台模型配置格式错误");
        }
    }

    private Set<String> embeddingNames(JsonNode config) {
        Set<String> names = new LinkedHashSet<String>();
        JsonNode configured = config.path("embeddingModels");
        if (configured.isArray()) for (JsonNode item : configured) {
            String name = item.asText("").trim();
            if (!name.isEmpty()) names.add(name);
        }
        return names;
    }

    private void appendEmbedding(List<Map<String, Object>> result, AiProviderConfig platform, JsonNode config, String name) {
        Map<String, Object> item = base(name, "embedding", platform.getDisplayName(), platform);
        item.put("pricing", configuredPricing(config, name, true));
        result.add(item);
    }

    private List<Map<String, Object>> discover(AiProviderConfig platform, JsonNode config) {
        if (platform.getId() == null) return Collections.emptyList();
        CachedModels cached = modelCache.get(platform.getId());
        long now = System.currentTimeMillis();
        if (cached != null && cached.expiresAt > now) return cached.models;
        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        String baseUrl = platform.getBaseUrl();
        if (baseUrl == null || baseUrl.trim().isEmpty()) return result;
        try {
            HttpHeaders headers = new HttpHeaders();
            String apiKey = platformApiKey(platform);
            if (apiKey != null) headers.setBearerAuth(apiKey);
            String path = config.path("modelsPath").asText("/models").trim();
            if (!path.startsWith("/")) path = "/" + path;
            String url = baseUrl.trim().replaceAll("/+$", "") + path;
            ResponseEntity<byte[]> response = client.exchange(url, HttpMethod.GET, new HttpEntity<Void>(headers), byte[].class);
            JsonNode root = mapper.readTree(response.getBody());
            JsonNode rows = root.isArray() ? root : root.path("data").isArray() ? root.path("data") : root.path("models");
            if (!rows.isArray()) return result;
            Set<String> ids = new HashSet<String>();
            for (JsonNode row : rows) {
                String id = row.path("id").asText(row.path("name").asText("")).trim();
                if (id.isEmpty() || !ids.add(id)) continue;
                Map<String, Object> item = base(id, row.path("type").asText("chat"),
                        row.path("owned_by").asText(platform.getDisplayName()), platform);
                item.put("created", row.path("created").isNumber() ? row.path("created").asLong() : null);
                item.put("pricing", configuredPricing(config, id));
                result.add(item);
            }
            modelCache.put(platform.getId(), new CachedModels(result, now + 300000L));
        } catch (Exception ignored) {
            modelCache.remove(platform.getId());
        }
        return result;
    }

    private String platformApiKey(AiProviderConfig platform) {
        try {
            JsonNode credential = mapper.readTree(platform.getCredentialJson() == null ? "{}" : platform.getCredentialJson());
            for (String field : new String[] {"apiKey", "api_key", "token", "accessToken", "adminApiKey"}) {
                String value = credential.path(field).asText("").trim();
                if (!value.isEmpty()) return value;
            }
        } catch (IOException ignored) { }
        return null;
    }

    private static final class CachedModels {
        final List<Map<String, Object>> models;
        final long expiresAt;
        CachedModels(List<Map<String, Object>> models, long expiresAt) {
            this.models = Collections.unmodifiableList(new ArrayList<Map<String, Object>>(models));
            this.expiresAt = expiresAt;
        }
    }

    private Map<String, Object> base(String id, String type, String providerName, AiProviderConfig platform) {
        Map<String, Object> item = new LinkedHashMap<String, Object>();
        item.put("id", id);
        item.put("object", "model");
        item.put("name", id);
        item.put("type", type == null ? "unknown" : type);
        item.put("owned_by", providerName == null ? platform.getDisplayName() : providerName);
        item.put("provider", platform.getProviderCode());
        item.put("platformId", platform.getId());
        return item;
    }

    private BigDecimal multiplier(AiProviderConfig platform) {
        try {
            JsonNode value = mapper.readTree(platform.getConfigJson() == null ? "{}" : platform.getConfigJson())
                    .path("acePointPricing").path("creditToPoints");
            BigDecimal result = value.isNumber() ? value.decimalValue() : BigDecimal.ONE;
            return result.signum() > 0 ? result : BigDecimal.ONE;
        } catch (IOException ex) {
            return BigDecimal.ONE;
        }
    }

    private Map<String, Object> configuredPricing(JsonNode config, String modelName) {
        return configuredPricing(config, modelName, false);
    }

    private Map<String, Object> configuredPricing(JsonNode config, String modelName, boolean inputOnly) {
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("source", "platform_token_pricing");
        JsonNode tokenPricing = config.path("tokenPricing");
        JsonNode model = tokenPricing.path("models").path(modelName);
        if (!model.isObject()) model = tokenPricing.path("models").path("default");
        BigDecimal input = pricingDecimal(model, "prompt");
        BigDecimal output = pricingDecimal(model, "completion");
        BigDecimal pointValue = pricingDecimal(tokenPricing, "pointValueCny");
        BigDecimal multiplier = pricingDecimal(tokenPricing, "billingMultiplier");
        if (input == null || (!inputOnly && output == null) || pointValue == null || multiplier == null
                || pointValue.signum() <= 0 || multiplier.signum() <= 0 || input.signum() < 0
                || (!inputOnly && output.signum() < 0)) {
            result.put("available", false);
            return result;
        }
        result.put("available", true);
        result.put("unit", "1M tokens");
        result.put("inputPointsPerMillion", input.multiply(multiplier).divide(pointValue, 4, java.math.RoundingMode.HALF_UP));
        result.put("outputPointsPerMillion", inputOnly ? null
                : output.multiply(multiplier).divide(pointValue, 4, java.math.RoundingMode.HALF_UP));
        result.put("billingMultiplier", multiplier);
        return result;
    }

    private BigDecimal pricingDecimal(JsonNode node, String field) {
        return node.path(field).isNumber() ? node.path(field).decimalValue() : null;
    }

    private Object number(JsonNode node, String field) { return node.path(field).isNumber() ? node.path(field).decimalValue() : null; }
    private Object points(JsonNode node, String field, BigDecimal multiplier) {
        return node.path(field).isNumber() ? node.path(field).decimalValue().multiply(multiplier) : null;
    }
}

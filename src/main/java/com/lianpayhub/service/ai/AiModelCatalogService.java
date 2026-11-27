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
        if (appId == null || appId.trim().isEmpty()) throw new BusinessException(ErrorCode.BAD_REQUEST, "appId 不能为空");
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
            if ("tokens".equals(model.getPricingKind())) {
                result.put("inputAceCreditsPerMillion", number(price, "input_credits"));
                result.put("outputAceCreditsPerMillion", number(price, "output_credits"));
                result.put("inputPointsPerMillion", points(price, "input_credits", multiplier));
                result.put("outputPointsPerMillion", points(price, "output_credits", multiplier));
            } else {
                result.put("minAceCredits", number(price, "min_credits"));
                result.put("maxAceCredits", number(price, "max_credits"));
                result.put("minPoints", points(price, "min_credits", multiplier));
                result.put("maxPoints", points(price, "max_credits", multiplier));
            }
            result.put("creditToPoints", multiplier);
            result.put("available", price.path("kind").isTextual());
        } catch (IOException ex) {
            result.put("available", false);
        }
        return result;
    }

    private void appendConfigured(List<Map<String, Object>> result, AiProviderConfig platform) {
        try {
            JsonNode config = mapper.readTree(platform.getConfigJson() == null ? "{}" : platform.getConfigJson());
            List<Map<String, Object>> discovered = discover(platform, config);
            if (!discovered.isEmpty()) {
                result.addAll(discovered);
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
            for (String name : modelNames) {
                Map<String, Object> item = base(name, "chat", platform.getDisplayName(), platform);
                item.put("pricing", configuredPricing(config, name));
                result.add(item);
            }
        } catch (IOException ex) {
            throw new BusinessException(ErrorCode.SERVER_ERROR, "AI 平台模型配置格式错误");
        }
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
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("source", "platform_token_pricing");
        JsonNode tokenPricing = config.path("tokenPricing");
        JsonNode model = tokenPricing.path("models").path(modelName);
        if (!model.isObject()) model = tokenPricing.path("models").path("default");
        BigDecimal input = pricingDecimal(model, "prompt");
        BigDecimal output = pricingDecimal(model, "completion");
        BigDecimal pointValue = pricingDecimal(tokenPricing, "pointValueCny");
        BigDecimal multiplier = pricingDecimal(tokenPricing, "billingMultiplier");
        if (input == null || output == null || pointValue == null || multiplier == null || pointValue.signum() <= 0) {
            result.put("available", false);
            return result;
        }
        result.put("available", true);
        result.put("unit", "1M tokens");
        result.put("inputPointsPerMillion", input.multiply(multiplier).divide(pointValue, 4, java.math.RoundingMode.HALF_UP));
        result.put("outputPointsPerMillion", output.multiply(multiplier).divide(pointValue, 4, java.math.RoundingMode.HALF_UP));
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

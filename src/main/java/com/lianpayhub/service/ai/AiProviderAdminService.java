package com.lianpayhub.service.ai;

import com.lianpayhub.common.config.CredentialJson;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.repository.AiProviderConfigRepository;
import com.lianpayhub.service.ai.provider.AiProviderRegistry;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

@Service
public class AiProviderAdminService {
    private final AiProviderConfigRepository repository;
    private final AiProviderRegistry registry;
    private final ObjectMapper objectMapper;
    private final AceDataBalanceService aceDataBalance;
    private final CredentialJson credentials;
    private final RestTemplate restTemplate = new RestTemplate();

    public AiProviderAdminService(AiProviderConfigRepository repository, AiProviderRegistry registry,
                                  ObjectMapper objectMapper, AceDataBalanceService aceDataBalance,
                                  CredentialJson credentials) {
        this.repository = repository;
        this.registry = registry;
        this.objectMapper = objectMapper;
        this.aceDataBalance = aceDataBalance;
        this.credentials = credentials;
    }

    @Transactional(readOnly = true)
    public List<AiProviderConfig> list() {
        return repository.findAll();
    }

    @Transactional(readOnly = true)
    public AiProviderConfig detail(Long id) {
        return repository.findById(id).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "AI平台不存在"));
    }

    @Transactional
    public AiProviderConfig create(String providerCode, String displayName, String baseUrl, String consoleBaseUrl, String configJson, String credentialJson) {
        String safeProviderCode = normalizeProviderCode(providerCode);
        registry.require(safeProviderCode);
        if ("acedata".equals(safeProviderCode)) {
            baseUrl = AceDataService.BASE_URL;
            consoleBaseUrl = null;
            credentialJson = aceCredentials(null, credentialJson);
            validateAceBalanceSettings(configJson, credentialJson);
        }
        if ("api2d".equals(safeProviderCode)) validateApi2dKey(credentialJson);
        if ("compatible".equals(safeProviderCode)) validateCompatible(baseUrl, credentialJson);
        if (ProviderModelCatalogService.managed(safeProviderCode)) {
            validateCompatible(baseUrl, managedCredential(credentialJson));
            configJson = normalizeManagedConfig(safeProviderCode, configJson);
        }
        return repository.save(new AiProviderConfig(safeProviderCode, displayName, baseUrl, consoleBaseUrl, configJson, credentialJson));
    }

    @Transactional
    public AiProviderConfig update(Long id, String displayName, String baseUrl, String consoleBaseUrl,
                                   String configJson, String credentialJson, boolean mergeCredentials) {
        AiProviderConfig config = detail(id);
        if ("acedata".equals(config.getProviderCode())) {
            baseUrl = AceDataService.BASE_URL;
            consoleBaseUrl = null;
            if (configJson == null) configJson = config.getConfigJson();
            credentialJson = aceCredentials(config.getCredentialJson(), credentialJson);
            validateAceBalanceSettings(configJson, credentialJson);
        } else if (mergeCredentials && credentialJson != null && !credentialJson.trim().isEmpty()) {
            credentialJson = credentials.merge(config.getCredentialJson(), credentialJson);
        }
        if ("api2d".equalsIgnoreCase(config.getProviderCode()) && credentialJson != null && !credentialJson.trim().isEmpty())
            validateApi2dKey(credentialJson);
        if ("compatible".equalsIgnoreCase(config.getProviderCode())) {
            validateCompatible(baseUrl, credentialJson == null ? config.getCredentialJson() : credentialJson);
        }
        if (ProviderModelCatalogService.managed(config.getProviderCode())) {
            validateCompatible(baseUrl, managedCredential(credentialJson == null || credentialJson.trim().isEmpty() ? config.getCredentialJson() : credentialJson));
            configJson = normalizeManagedConfig(config.getProviderCode(), configJson == null ? config.getConfigJson() : configJson);
        }
        config.update(displayName, baseUrl, consoleBaseUrl, configJson, credentialJson);
        return repository.save(config);
    }

    @Transactional
    public AiProviderConfig changeStatus(Long id, boolean enabled) {
        AiProviderConfig config = detail(id);
        config.changeEnabled(enabled);
        return repository.save(config);
    }

    @Transactional
    public void delete(Long id) {
        repository.delete(detail(id));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> moacodeUsage(Long id) {
        AiProviderConfig config = requireMoacode(id);
        String cookie = credential(config, "usageCookie", "forwardKey", "cookie");
        if (cookie == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "MoaCode Cookie 未配置，无法查询余额和用量");
        }
        String baseUrl = accountBaseUrl(config);
        Map<String, Object> balance = getJson(baseUrl + "/api/v1/user/balance", cookie);
        Map<String, Object> usage = getJson(baseUrl + "/api/v1/user/usage/summary", cookie);
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("providerCode", config.getProviderCode());
        result.put("balanceSummary", balanceSummary(balance));
        result.put("usageSummary", usageSummary(usage));
        result.put("raw", raw("balance", balance, "usage", usage));
        return result;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> accountBalance(Long id) {
        AiProviderConfig config = detail(id);
        if ("acedata".equalsIgnoreCase(config.getProviderCode())) {
            return aceDataBalance.accountBalance(config);
        }
        if ("deepseek".equalsIgnoreCase(config.getProviderCode())) {
            return deepSeekAccountBalance(config);
        }
        if ("moacode".equalsIgnoreCase(config.getProviderCode())) {
            Map<String, Object> usage = moacodeUsage(id);
            Map<String, Object> balanceSummary = map(usage.get("balanceSummary"));
            Object available = firstText(value(balanceSummary, "totalBalance"), value(balanceSummary, "balance"),
                    value(balanceSummary, "subscriptionBalance"), value(balanceSummary, "payAsYouGoBalance"));
            Map<String, Object> result = new LinkedHashMap<String, Object>();
            result.put("providerCode", config.getProviderCode());
            result.put("keyStatus", "active");
            result.put("currencyUnit", "moacode_balance");
            result.put("availableBalance", numberOrValue(available));
            result.put("balanceSummary", balanceSummary);
            result.put("usageSummary", usage.get("usageSummary"));
            result.put("raw", usage.get("raw"));
            result.put("fetchedAt", System.currentTimeMillis());
            return result;
        }
        throw new BusinessException(ErrorCode.BAD_REQUEST, "该 AI 平台暂不支持余额查询");
    }

    private Map<String, Object> deepSeekAccountBalance(AiProviderConfig config) {
        String apiKey = credential(config, "adminApiKey", "modelApiKey", "apiKey");
        if (apiKey == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "DeepSeek API Key 未配置，无法查询余额");
        }
        String baseUrl = firstText(config.getBaseUrl(), "https://api.deepseek.com/v1");
        baseUrl = baseUrl.replaceAll("/+$", "");
        Map<String, Object> raw = getJsonWithBearer(baseUrl + "/user/balance", apiKey);
        List<Map<String, Object>> balanceInfos = rows(data(raw), "balance_infos");
        double total = 0;
        for (Map<String, Object> info : balanceInfos) {
            Double amount = number(firstText(value(info, "total_balance"), value(info, "granted_balance")));
            if (amount != null) total += amount;
        }
        Map<String, Object> summary = new LinkedHashMap<String, Object>();
        summary.put("balanceInfos", balanceInfos);
        summary.put("totalBalance", total);
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("providerCode", config.getProviderCode());
        result.put("keyStatus", "active");
        result.put("currencyUnit", "CNY");
        result.put("availableBalance", total);
        result.put("balanceSummary", summary);
        result.put("raw", raw);
        result.put("fetchedAt", System.currentTimeMillis());
        return result;
    }

    private String managedCredential(String json) {
        try {
            JsonNode root = objectMapper.readTree(json == null ? "{}" : json);
            if (root == null || !root.isObject()) throw new IllegalArgumentException();
            String key = "";
            for (String field : new String[] {"modelApiKey", "apiKey", "adminApiKey"}) {
                String candidate = root.path(field).asText("").trim();
                if (!candidate.isEmpty()) { key = candidate; break; }
            }
            com.fasterxml.jackson.databind.node.ObjectNode result = objectMapper.createObjectNode();
            result.put("apiKey", key); return result.toString();
        } catch (Exception ex) { throw new BusinessException(ErrorCode.BAD_REQUEST, "请填写模型 API Key"); }
    }

    private String normalizeManagedConfig(String provider, String json) {
        try {
            JsonNode parsed = objectMapper.readTree(json == null || json.trim().isEmpty() ? "{}" : json);
            if (parsed == null || !parsed.isObject()) throw new IllegalArgumentException();
            com.fasterxml.jackson.databind.node.ObjectNode root = (com.fasterxml.jackson.databind.node.ObjectNode) parsed;
            if ("moacode".equals(provider)) {
                com.lianpayhub.service.ai.provider.MoacodeEndpoints.validate(root);
                root.put("apiType", com.lianpayhub.service.ai.provider.MoacodeEndpoints.gptApiType(root));
            }
            JsonNode existing = root.path("modelPointPricing");
            if (!existing.isMissingNode() && !existing.isObject()) throw new IllegalArgumentException();
            com.fasterxml.jackson.databind.node.ObjectNode pricing = existing.isObject()
                    ? (com.fasterxml.jackson.databind.node.ObjectNode) existing : objectMapper.createObjectNode();
            for (String field : new String[] {"currencyToPoints", "billingMultiplier"}) {
                java.math.BigDecimal fallback = new java.math.BigDecimal("billingMultiplier".equals(field) ? "1.5" : "100");
                JsonNode value = pricing.path(field);
                if (!value.isMissingNode() && !value.isNumber()) throw new IllegalArgumentException();
                java.math.BigDecimal decimal = value.isNumber() ? value.decimalValue() : fallback;
                if (decimal.signum() <= 0 || decimal.compareTo(new java.math.BigDecimal("1000000000")) > 0)
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "点数折算和倍率必须大于 0 且不超过 1000000000");
                pricing.put(field, decimal);
            }
            root.set("modelPointPricing", pricing);
            root.remove("tokenPricing");
            root.put("supportsStreaming", false);
            root.put("billingMode", "internal_ledger");
            return objectMapper.writeValueAsString(root);
        } catch (BusinessException ex) { throw ex;
        } catch (Exception ex) { throw new BusinessException(ErrorCode.BAD_REQUEST, "模型计费配置格式错误"); }
    }

    private String aceCredentials(String previousJson, String patchJson) {
        ObjectNode credentials = aceSettings(previousJson);
        ObjectNode patch = aceSettings(patchJson);
        String apiKey = patch.path("apiKey").asText("").trim();
        if (!apiKey.isEmpty()) credentials.put("apiKey", apiKey);
        if (credentials.path("apiKey").asText("").trim().isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请填写 ACE Data API Key");
        }
        if (patch.has(AceDataBalanceService.PLATFORM_TOKEN)) {
            String token = patch.path(AceDataBalanceService.PLATFORM_TOKEN).asText("").trim();
            if (token.isEmpty()) {
                credentials.remove(AceDataBalanceService.PLATFORM_TOKEN);
            } else {
                if (token.chars().anyMatch(c -> c <= 32 || c >= 127)) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "ACE Data 账户令牌格式错误");
                }
                credentials.put(AceDataBalanceService.PLATFORM_TOKEN, token);
            }
        }
        return credentials.toString();
    }

    private void validateAceBalanceSettings(String configJson, String credentialJson) {
        String id = aceSettings(configJson).path(AceDataBalanceService.APPLICATION_ID).asText("").trim();
        if (!id.isEmpty()) {
            AceDataBalanceService.validateApplicationId(id);
            if (aceSettings(credentialJson).path(AceDataBalanceService.PLATFORM_TOKEN).asText("").trim().isEmpty()) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "请填写 ACE Data 账户令牌");
            }
        }
    }

    private ObjectNode aceSettings(String json) {
        try {
            JsonNode root = objectMapper.readTree(json == null || json.trim().isEmpty() ? "{}" : json);
            if (root instanceof ObjectNode) return (ObjectNode) root;
        } catch (java.io.IOException ignored) {
            // Report the format error without including the submitted JSON.
        }
        throw new BusinessException(ErrorCode.BAD_REQUEST, "ACE Data 配置 JSON 格式错误");
    }

    private void validateApi2dKey(String credentialJson) {
        try {
            JsonNode root = objectMapper.readTree(credentialJson == null ? "{}" : credentialJson);
            String key = root.path("apiKey").asText(root.path("modelApiKey").asText("")).trim();
            if (key.isEmpty()) throw new BusinessException(ErrorCode.BAD_REQUEST, "请填写 API2D 主账号模型 API Key");
        } catch (java.io.IOException ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "API2D 凭据格式错误");
        }
    }

    private void validateCompatible(String baseUrl, String credentialJson) {
        if (baseUrl == null || !baseUrl.trim().matches("https?://[^\\s]+"))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请填写 OpenAI 兼容接口的 HTTP(S) Base URL");
        try {
            JsonNode root = objectMapper.readTree(credentialJson == null ? "{}" : credentialJson);
            if (root.path("apiKey").asText("").trim().isEmpty())
                throw new BusinessException(ErrorCode.BAD_REQUEST, "请填写 OpenAI 兼容接口的 API Key");
        } catch (java.io.IOException ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "OpenAI 兼容接口凭据格式错误");
        }
    }

    private String normalizeProviderCode(String providerCode) {
        if (providerCode == null || providerCode.trim().isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "AI平台编码不能为空");
        }
        return providerCode.trim().toLowerCase();
    }

    private AiProviderConfig requireMoacode(Long id) {
        AiProviderConfig config = detail(id);
        if (!"moacode".equalsIgnoreCase(config.getProviderCode())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "该接口仅支持 MoaCode 平台");
        }
        return config;
    }

    private String accountBaseUrl(AiProviderConfig config) {
        String baseUrl = firstText(config.getConsoleBaseUrl(), config.getBaseUrl(), "https://api.moacode.com");
        baseUrl = baseUrl.replaceAll("/+$", "");
        return baseUrl.replaceAll("(?i)/v1$", "");
    }

    private Map<String, Object> getJson(String url, String cookie) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setAccept(java.util.Collections.singletonList(MediaType.APPLICATION_JSON));
            if (cookie != null && !cookie.trim().isEmpty()) {
                headers.add(HttpHeaders.COOKIE, cookie.trim());
            }
            ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.GET,
                    new HttpEntity<Void>(headers), String.class);
            String body = response.getBody() == null ? "{}" : response.getBody();
            return objectMapper.readValue(body, Map.class);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.SERVER_ERROR, "MoaCode 查询失败: " + ex.getMessage());
        }
    }

    private Map<String, Object> getJsonWithBearer(String url, String apiKey) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setAccept(java.util.Collections.singletonList(MediaType.APPLICATION_JSON));
            headers.setBearerAuth(apiKey.trim());
            ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.GET,
                    new HttpEntity<Void>(headers), String.class);
            String body = response.getBody() == null ? "{}" : response.getBody();
            return objectMapper.readValue(body, Map.class);
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.SERVER_ERROR, "AI 平台余额查询失败: " + ex.getMessage());
        }
    }

    private Map<String, Object> balanceSummary(Map<String, Object> raw) {
        Map<String, Object> data = data(raw);
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        copy(result, data, "balance", "balance");
        copy(result, data, "totalBalance", "total_balance", "totalBalance");
        copy(result, data, "subscriptionBalance", "subscription_balance", "subscriptionBalance");
        copy(result, data, "payAsYouGoBalance", "pay_as_you_go_balance", "payAsYouGoBalance");
        copy(result, data, "weeklyLimit", "weekly_limit", "weeklyLimit");
        copy(result, data, "weeklySpentBalance", "weekly_spent_balance", "weeklySpentBalance");
        copy(result, data, "balancePreference", "balance_preference", "balancePreference");
        return result;
    }

    private Map<String, Object> usageSummary(Map<String, Object> raw) {
        Map<String, Object> data = data(raw);
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        copy(result, data, "firstRequestAt", "first_request_at", "firstRequestAt");
        copy(result, data, "lastRequestAt", "last_request_at", "lastRequestAt");
        copy(result, data, "totalRequests", "total_requests", "totalRequests");
        copy(result, data, "totalInputTokens", "total_input_tokens", "totalInputTokens");
        copy(result, data, "totalOutputTokens", "total_output_tokens", "totalOutputTokens");
        copy(result, data, "totalCacheCreationTokens", "total_cache_creation_tokens", "totalCacheCreationTokens");
        copy(result, data, "totalCacheReadTokens", "total_cache_read_tokens", "totalCacheReadTokens");
        copy(result, data, "totalCost", "total_cost", "totalCost");
        result.put("models", modelUsageRows(data.get("model_stats")));
        return result;
    }

    private Double number(Object value) {
        if (value == null) return null;
        try {
            double parsed = Double.parseDouble(String.valueOf(value));
            return Double.isFinite(parsed) ? parsed : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private List<Map<String, Object>> modelUsageRows(Object value) {
        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        if (!(value instanceof Map)) {
            return result;
        }
        Map<?, ?> stats = (Map<?, ?>) value;
        for (Map.Entry<?, ?> entry : stats.entrySet()) {
            Map<String, Object> row = map(entry.getValue());
            Map<String, Object> item = new LinkedHashMap<String, Object>();
            item.put("model", String.valueOf(entry.getKey()));
            item.put("requests", value(row, "requests"));
            item.put("inputTokens", value(row, "input_tokens"));
            item.put("outputTokens", value(row, "output_tokens"));
            item.put("cacheCreationTokens", value(row, "cache_creation_tokens"));
            item.put("cacheReadTokens", value(row, "cache_read_tokens"));
            item.put("cost", value(row, "cost"));
            result.add(item);
        }
        return result;
    }

    private List<Map<String, Object>> rows(Map<String, Object> raw, String field) {
        Object data = raw.get("data");
        Map<String, Object> root = data instanceof Map ? map(data) : raw;
        Object value = root.get(field);
        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        if (!(value instanceof List)) {
            return result;
        }
        for (Object item : (List<?>) value) {
            result.add(map(item));
        }
        return result;
    }

    private Map<String, Object> data(Map<String, Object> raw) {
        Object data = raw.get("data");
        return data instanceof Map ? map(data) : raw;
    }

    private Map<String, Object> raw(String key1, Object value1, String key2, Object value2) {
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put(key1, value1);
        result.put(key2, value2);
        return result;
    }

    private Map<String, Object> map(Object value) {
        if (value instanceof Map) {
            Map<String, Object> result = new LinkedHashMap<String, Object>();
            Map<?, ?> source = (Map<?, ?>) value;
            for (Map.Entry<?, ?> entry : source.entrySet()) {
                result.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            return result;
        }
        return new LinkedHashMap<String, Object>();
    }

    private void copy(Map<String, Object> target, Map<String, Object> source, String targetKey, String... sourceKeys) {
        for (String sourceKey : sourceKeys) {
            Object value = source.get(sourceKey);
            if (value != null) {
                target.put(targetKey, value);
                return;
            }
        }
        target.put(targetKey, null);
    }

    private String credential(AiProviderConfig config, String... fields) {
        try {
            JsonNode root = objectMapper.readTree(config.getCredentialJson() == null ? "{}" : config.getCredentialJson());
            for (String field : fields) {
                String value = root.path(field).asText(null);
                if (value != null && !value.trim().isEmpty()) {
                    return value.trim();
                }
            }
            return null;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "AI平台凭据 JSON 格式错误");
        }
    }

    private Object value(Map<String, Object> source, String key) {
        return source.get(key);
    }

    private String firstText(Object... values) {
        for (Object value : values) {
            if (value != null && !String.valueOf(value).trim().isEmpty()) {
                return String.valueOf(value).trim();
            }
        }
        return null;
    }

    private Object numberOrValue(Object value) {
        Double number = number(value);
        return number == null ? value : number;
    }
}

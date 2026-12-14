package com.lianpayhub.service.ai;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.*;
import com.lianpayhub.repository.*;
import com.lianpayhub.service.ai.provider.MoacodeEndpoints;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.util.regex.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

/** Persistent catalogs; public/client reads never depend on upstream availability. */
@Service
public class ProviderModelCatalogService {
    private final AiModelCatalogSnapshotRepository snapshots;
    private final AiProviderConfigRepository platforms;
    private final ObjectMapper mapper;
    private final RestTemplate client;
    private final Object[] refreshLocks = new Object[32];
    private static final String DEEPSEEK_PRICES = "https://api-docs.deepseek.com/zh-cn/quick_start/pricing";

    public ProviderModelCatalogService(AiModelCatalogSnapshotRepository snapshots,
                                       AiProviderConfigRepository platforms, ObjectMapper mapper) {
        this.snapshots = snapshots; this.platforms = platforms; this.mapper = mapper;
        for (int i = 0; i < refreshLocks.length; i++) refreshLocks[i] = new Object();
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory() {
            @Override protected void prepareConnection(java.net.HttpURLConnection connection, String method) throws java.io.IOException {
                super.prepareConnection(connection, method); connection.setInstanceFollowRedirects(false);
            }
        };
        factory.setConnectTimeout(5000); factory.setReadTimeout(15000);
        client = new RestTemplate(factory);
    }
    public static boolean managed(String code) {
        return "moacode".equalsIgnoreCase(code) || "deepseek".equalsIgnoreCase(code);
    }
    public List<JsonNode> models(AiProviderConfig platform) {
        AiModelCatalogSnapshot snapshot = snapshots.findById(platform.getId()).orElse(null);
        return models(platform, snapshot);
    }
    private List<JsonNode> models(AiProviderConfig platform, AiModelCatalogSnapshot snapshot) {
        if (snapshot == null || snapshot.getModelsJson() == null) return Collections.emptyList();
        try {
            List<JsonNode> models = new ArrayList<JsonNode>();
            for (JsonNode model : mapper.readTree(snapshot.getModelsJson())) {
                normalizeRates(platform, model.path("rates"));
                models.add(model);
            }
            return models;
        } catch (Exception ex) { throw new BusinessException(ErrorCode.SERVER_ERROR, "模型价格目录读取失败"); }
    }
    public JsonNode requireRates(AiProviderConfig platform, String name) {
        return requireRates(platform, name, "chat");
    }

    public JsonNode requireRates(AiProviderConfig platform, String name, String type) {
        AiModelCatalogSnapshot snapshot = snapshots.findById(platform.getId()).orElse(null);
        if (snapshot != null && snapshot.getModelsJson() != null) {
            String json = snapshot.getModelsJson();
            try (JsonParser parser = mapper.getFactory().createParser(json)) {
                if (parser.nextToken() == JsonToken.START_ARRAY
                        && !mapper.isEnabled(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
                        && !mapper.isEnabled(DeserializationFeature.USE_LONG_FOR_INTS)
                        && !mapper.isEnabled(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)) {
                    JsonNode rates = null;
                    JsonToken token;
                    while ((token = parser.nextToken()) != JsonToken.END_ARRAY) {
                        if (token == null) throw new IOException("Unclosed model catalog");
                        if (rates != null || token != JsonToken.START_OBJECT) {
                            // Validate the entire array before charging, without allocating the remaining model trees.
                            parser.skipChildren();
                            continue;
                        }
                        int start = (int) parser.getTokenLocation().getCharOffset();
                        if (mightMatchId(parser, name)) {
                            int end = (int) parser.getCurrentLocation().getCharOffset();
                            JsonNode model = mapper.readTree(json.substring(start, end));
                            if (matchesModel(platform, name, type, model)) rates = model.path("rates");
                        }
                    }
                    if (mapper.isEnabled(DeserializationFeature.FAIL_ON_TRAILING_TOKENS) && parser.nextToken() != null)
                        throw new IOException("Trailing model catalog content");
                    if (rates != null) return normalizeRates(platform, rates);
                } else {
                    for (JsonNode model : models(platform, snapshot)) {
                        if (matchesModel(platform, name, type, model)) return model.path("rates");
                    }
                }
            } catch (IOException ex) {
                throw new BusinessException(ErrorCode.SERVER_ERROR, "模型价格目录读取失败");
            }
        }
        throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "模型价格尚未同步，暂不可计费调用");
    }
    private boolean mightMatchId(JsonParser parser, String name) throws IOException {
        boolean matches = name.isEmpty();
        JsonToken token;
        while ((token = parser.nextToken()) != JsonToken.END_OBJECT) {
            if (token != JsonToken.FIELD_NAME) throw new IOException("Invalid model catalog object");
            boolean id = "id".equals(parser.currentName());
            JsonToken value = parser.nextToken();
            // Legacy non-string ids are evaluated using JsonNode.asText on the candidate object.
            // The last occurrence wins, as it does when reading the object as a tree.
            if (id) matches = value != JsonToken.VALUE_STRING || name.equals(parser.getText());
            parser.skipChildren();
        }
        return matches;
    }
    private boolean matchesModel(AiProviderConfig platform, String name, String type, JsonNode model) {
        return name.equals(model.path("id").asText()) && type.equals(model.path("type").asText("chat"))
                && model.path("rates").isObject() && modelUsable(platform, model);
    }
    private JsonNode normalizeRates(AiProviderConfig platform, JsonNode rates) {
        // Older MoaCode snapshots already contain the original CNY amounts.
        if ("moacode".equalsIgnoreCase(platform.getProviderCode()) && rates.isObject())
            ((ObjectNode) rates).put("currency", "CNY");
        return rates;
    }
    public boolean modelUsable(AiProviderConfig platform, JsonNode model) {
        if (!"moacode".equals(platform.getProviderCode())) return true;
        try {
            return modelUsable(platform, model, platformConfig(platform));
        } catch (BusinessException ex) { return false; }
    }
    boolean modelUsable(AiProviderConfig platform, JsonNode model, JsonNode config) {
        if (!"moacode".equals(platform.getProviderCode())) return true;
        try {
            String family = MoacodeEndpoints.family(model.path("id").asText());
            String path = MoacodeEndpoints.path(config, family);
            if (model.has("upstreamPath")) return path.equals(model.path("upstreamPath").asText());
            if ("manual".equals(config.path("upstreamMode").asText())) return false;
            return !"gpt".equals(family) || !model.has("apiType")
                    || MoacodeEndpoints.gptApiType(config).equals(model.path("apiType").asText());
        } catch (Exception ex) { return false; }
    }

    public JsonNode pointConfig(AiProviderConfig platform) {
        return pointConfig(platform, platformConfig(platform));
    }
    JsonNode platformConfig(AiProviderConfig platform) {
        try {
            return mapper.readTree(platform.getConfigJson() == null ? "{}" : platform.getConfigJson());
        } catch (IOException ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "AI 点数配置格式错误");
        }
    }
    JsonNode pointConfig(AiProviderConfig platform, JsonNode config) {
        if (config.path("modelPointPricing").isObject()) return config.path("modelPointPricing");
        ObjectNode fallback = mapper.createObjectNode();
        JsonNode legacy = config.path("tokenPricing");
        if (legacy.path("billingMultiplier").isNumber()) fallback.set("billingMultiplier", legacy.get("billingMultiplier"));
        BigDecimal pointValue = legacy.path("pointValueCny").isNumber() ? legacy.path("pointValueCny").decimalValue() : null;
        if ("deepseek".equals(platform.getProviderCode()) && pointValue != null && pointValue.signum() > 0)
            fallback.put("currencyToPoints", BigDecimal.ONE.divide(pointValue, 12, java.math.RoundingMode.HALF_UP));
        return fallback;
    }
    public BigDecimal currencyToPoints(AiProviderConfig platform) {
        return currencyToPoints(pointConfig(platform));
    }
    static BigDecimal currencyToPoints(JsonNode pricing) {
        JsonNode value = pricing.path("currencyToPoints");
        return value.isNumber() ? value.decimalValue() : new BigDecimal("100");
    }
    public BigDecimal multiplier(AiProviderConfig platform) {
        return multiplier(pointConfig(platform));
    }
    static BigDecimal multiplier(JsonNode pricing) {
        JsonNode value = pricing.path("billingMultiplier");
        return value.isNumber() ? value.decimalValue() : new BigDecimal("1.5");
    }
    public Map<String, Object> status(Long platformId) {
        AiProviderConfig platform = requirePlatform(platformId);
        AiModelCatalogSnapshot snapshot = snapshots.findById(platformId).orElse(null);
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("platformId", platformId);
        result.put("models", models(platform, snapshot));
        result.put("lastSuccessAt", snapshot == null ? null : snapshot.getLastSuccessAt());
        result.put("lastAttemptAt", snapshot == null ? null : snapshot.getLastAttemptAt());
        result.put("lastError", snapshot == null ? null : snapshot.getLastError());
        result.put("usingPreviousCatalog", snapshot != null && snapshot.getLastError() != null && snapshot.getModelsJson() != null);
        JsonNode pricing = pointConfig(platform);
        result.put("currencyToPoints", currencyToPoints(pricing));
        result.put("billingMultiplier", multiplier(pricing));
        return result;
    }
    /** Network and validation complete before replacing the snapshot in a short repository transaction. */
    public Map<String, Object> refresh(Long platformId) {
        synchronized (refreshLocks[Math.floorMod(platformId.hashCode(), refreshLocks.length)]) {
            AiProviderConfig platform = requirePlatform(platformId);
            AiModelCatalogSnapshot snapshot = snapshots.findById(platformId).orElse(new AiModelCatalogSnapshot(platformId));
            try {
                List<ObjectNode> fetched = "moacode".equals(platform.getProviderCode()) ? fetchMoacode(platform) : fetchDeepSeek(platform);
                if (fetched.isEmpty()) throw new IllegalStateException("Empty catalog");
                snapshot.succeed(mapper.writeValueAsString(fetched));
            } catch (Exception ex) {
                // Never persist remote response bodies, credentials, cookies or exception URLs.
                snapshot.fail("模型目录同步失败，请检查地址、凭据或上游价格格式；保留上次成功目录");
            }
            snapshots.saveAndFlush(snapshot);
            return status(platformId);
        }
    }
    public void refreshDue(long successIntervalMs, long retryIntervalMs) {
        LocalDateTime now = LocalDateTime.now();
        for (AiProviderConfig platform : platforms.findAll()) {
            if (!platform.isEnabled() || !managed(platform.getProviderCode())) continue;
            AiModelCatalogSnapshot old = snapshots.findById(platform.getId()).orElse(null);
            if (old != null && old.getLastAttemptAt() != null && old.getLastAttemptAt().plusNanos(retryIntervalMs * 1000000).isAfter(now)) continue;
            if (old != null && old.getLastError() == null && old.getLastSuccessAt() != null
                    && old.getLastSuccessAt().plusNanos(successIntervalMs * 1000000).isAfter(now)) continue;
            refresh(platform.getId());
        }
    }
    private AiProviderConfig requirePlatform(Long id) {
        AiProviderConfig platform = platforms.findById(id).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "AI 平台不存在"));
        if (!managed(platform.getProviderCode())) throw new BusinessException(ErrorCode.BAD_REQUEST, "该平台不使用模型价格目录");
        return platform;
    }
    private String get(String url, String key) { return get(url, key, null); }
    private String get(String url, String key, String cookie) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.USER_AGENT, "Mozilla/5.0");
        if (cookie != null && !cookie.isEmpty()) headers.set(HttpHeaders.COOKIE, cookie);
        if (key != null && !key.isEmpty()) headers.setBearerAuth(key);
        byte[] body = client.exchange(url, HttpMethod.GET, new HttpEntity<Void>(headers), byte[].class).getBody();
        if (body == null) throw new IllegalStateException("Empty response");
        return new String(body, StandardCharsets.UTF_8);
    }
    private String apiKey(AiProviderConfig platform) throws Exception {
        JsonNode c = mapper.readTree(platform.getCredentialJson() == null ? "{}" : platform.getCredentialJson());
        for (String field : new String[] {"modelApiKey", "apiKey", "adminApiKey"})
            if (!c.path(field).asText("").trim().isEmpty()) return c.path(field).asText().trim();
        return null;
    }
    private String base(AiProviderConfig p) {
        if (p.getBaseUrl() == null || p.getBaseUrl().trim().isEmpty()) throw new IllegalStateException("Missing base URL");
        String base = p.getBaseUrl().trim().replaceAll("/+$", "");
        return "moacode".equals(p.getProviderCode()) ? base.replaceAll("(?i)/v1$", "") + "/v1" : base;
    }
    private JsonNode rows(JsonNode root, String field) {
        if (root.isArray()) return root;
        if (root.path("data").isArray()) return root.path("data");
        if (root.path("data").isObject()) root = root.path("data");
        if (!root.path(field).isArray()) throw new IllegalStateException("Invalid catalog response");
        return root.path(field);
    }
    private List<ObjectNode> fetchMoacode(AiProviderConfig p) throws Exception {
        String origin = p.getConsoleBaseUrl() == null || p.getConsoleBaseUrl().trim().isEmpty() ? base(p) : p.getConsoleBaseUrl().trim();
        origin = origin.replaceAll("/+$", "").replaceAll("(?i)/v1$", "");
        JsonNode rows = rows(mapper.readTree(get(origin + "/api/v1/public/models", null)), "models");
        String source = origin + "/api/v1/public/models";
        JsonNode config = mapper.readTree(p.getConfigJson() == null ? "{}" : p.getConfigJson());
        List<ObjectNode> models = rows.path(0).has("provider_id")
                ? fetchMoacodeRoutes(p, origin, rows, MoacodeEndpoints.gptApiType(config), source)
                : parseMoacode(rows, source);
        for (ObjectNode model : models)
            model.put("upstreamPath", MoacodeEndpoints.path(config, MoacodeEndpoints.family(model.path("id").asText())));
        return models;
    }

    private List<ObjectNode> fetchMoacodeRoutes(AiProviderConfig p, String origin, JsonNode rows, String apiType, String source) throws Exception {
        JsonNode providers = rows(mapper.readTree(get(origin + "/api/v1/public/providers", null)), "providers");
        JsonNode visible = rows(mapper.readTree(get(base(p) + "/models", apiKey(p))), "models");
        JsonNode credentials = mapper.readTree(p.getCredentialJson() == null ? "{}" : p.getCredentialJson());
        String cookie = credentials.path("usageCookie").asText(credentials.path("cookie").asText(""));
        JsonNode availability = mapper.createObjectNode();
        if (!cookie.isEmpty()) {
            availability = mapper.readTree(get(origin + "/api/v1/user/available-providers", null, cookie));
            if (availability.path("data").isObject()) availability = availability.path("data");
        }
        return selectMoacode(rows, providers, visible, availability, apiType, source);
    }
    /** Select the account's protocol-compatible route; published prices already include route multipliers. */
    public List<ObjectNode> selectMoacode(JsonNode prices, JsonNode providers, JsonNode visible, JsonNode availability,
                                           String apiType, String source) {
        String context = availability.path("is_team_member").asBoolean(false) ? "team"
                : availability.path("has_subscription").asBoolean(false) ? "subscription" : "payg";
        Map<Long, JsonNode> routes = new LinkedHashMap<Long, JsonNode>();
        Map<Long, BigDecimal> multipliers = new HashMap<Long, BigDecimal>();
        for (JsonNode provider : providers) routes.put(provider.path("id").asLong(), provider);
        for (JsonNode entry : availability.path("providers")) {
            if (!context.equals(entry.path("source").asText())) continue;
            JsonNode provider = entry.path("provider");
            routes.put(provider.path("id").asLong(), provider);
            multipliers.put(provider.path("id").asLong(), nonnegative(entry, "rate_multiplier", BigDecimal.ONE));
        }
        List<ObjectNode> result = new ArrayList<ObjectNode>();
        for (JsonNode model : visible) {
            String name = model.path("id").asText();
            String family = MoacodeEndpoints.family(name);
            String protocol = "claude".equals(family) ? "claude"
                    : "gemini".equals(family) ? "google"
                    : "chat_completions".equals(apiType) ? "openai_legacy" : "openai";
            JsonNode priority = availability.path("provider_priority_by_context").path(context).path(protocol);
            if (availability.path("provider_priority_by_context").isObject() && !priority.isArray()) continue;
            List<Long> candidates = new ArrayList<Long>();
            if (priority.isArray()) for (JsonNode id : priority) candidates.add(id.asLong());
            else candidates.addAll(routes.keySet());
            List<ObjectNode> matches = new ArrayList<ObjectNode>();
            for (Long routeId : candidates) {
                JsonNode route = routes.get(routeId);
                if (route == null || !route.path("is_enabled").asBoolean(true) || !contains(route.path("protocols"), protocol)
                        || !contains(route.path("allowed_models"), name)) continue;
                JsonNode price = null;
                for (JsonNode candidate : prices) if (name.equals(candidate.path("model_name").asText())
                        && candidate.path("provider_id").asLong() == routeId) { price = candidate; break; }
                if (price == null) for (JsonNode candidate : prices)
                    if (name.equals(candidate.path("model_name").asText())) { price = candidate; break; }
                if (price == null || price.path("supports_video_generation").asBoolean(false)
                        || (contains(price.path("metadata").path("output_modalities"), "image") && !imageModel(name))) continue;
                ObjectNode selected = (ObjectNode) price.deepCopy();
                BigDecimal publishedMultiplier = nonnegative(price, "rate_multiplier", BigDecimal.ONE);
                BigDecimal actualMultiplier = multipliers.containsKey(routeId) ? multipliers.get(routeId)
                        : nonnegative(route, "rate_multiplier", publishedMultiplier);
                if (publishedMultiplier.signum() <= 0) throw new IllegalStateException("Cannot resolve route price");
                BigDecimal ratio = actualMultiplier.divide(publishedMultiplier, 16, java.math.RoundingMode.HALF_UP);
                for (String field : new String[] {"input_token_price", "output_token_price", "cache_read_token_price", "cache_creation_token_price", "request_price"})
                    if (price.hasNonNull(field)) selected.put(field, nonnegative(price, field, null).multiply(ratio));
                selected.put("provider_id", routeId); selected.put("rate_multiplier", actualMultiplier);
                ObjectNode normalized = parseMoacode(mapper.createArrayNode().add(selected), source).get(0);
                normalized.put("apiType", "google".equals(protocol) ? "generate_content" : "claude".equals(protocol) ? "messages" : apiType);
                normalized.put("upstreamProviderId", routeId);
                normalized.put("billingContext", context);
                normalized.put("owned_by", price.path("vendor").asText(model.path("owned_by").asText("OpenAI")));
                ((ObjectNode) normalized.get("rates")).put("ratePolicy", "account_priority");
                matches.add(normalized);
                if (priority.isArray()) break;
            }
            if (matches.isEmpty()) continue;
            ObjectNode selected = matches.get(0);
            if (!priority.isArray()) for (ObjectNode other : matches)
                if (!selected.path("rates").equals(other.path("rates"))) throw new IllegalStateException("Account route priority required");
            result.add(selected);
        }
        return result;
    }
    private boolean contains(JsonNode values, String expected) {
        for (JsonNode value : values) if (expected.equals(value.asText())) return true;
        return false;
    }

    private boolean imageModel(String id) {
        return "gemini-3-pro-image".equals(id) || "gemini-3.1-flash-image-preview".equals(id);
    }

    /** Ambiguous per-channel prices must not silently pick an arbitrary supplier. */
    public List<ObjectNode> parseMoacode(JsonNode rows, String source) {
        Map<String, ObjectNode> result = new LinkedHashMap<String, ObjectNode>();
        for (JsonNode row : rows) {
            if (row.path("enabled").isBoolean() && !row.path("enabled").asBoolean()) continue;
            String id = row.path("model_name").asText(row.path("modelName").asText(row.path("id").asText(""))).trim();
            if (id.isEmpty() || id.length() > 191) throw new IllegalStateException("Invalid model id");
            ObjectNode rates = mapper.createObjectNode();
            // MoaCode labels the amounts as USD in its console, but the numeric rates are
            // treated as CNY for billing. Keep the amounts as published without FX conversion.
            rates.put("currency", "CNY"); rates.put("unit", "1M tokens");
            BigDecimal factor = nonnegative(row, "rate_multiplier", BigDecimal.ONE);
            rates.put("prompt", nonnegative(row, "input_token_price", null));
            rates.put("completion", nonnegative(row, "output_token_price", null));
            if (row.hasNonNull("cache_read_token_price")) rates.put("cacheHit", nonnegative(row, "cache_read_token_price", null));
            if (row.hasNonNull("cache_creation_token_price")) rates.put("cacheWrite", nonnegative(row, "cache_creation_token_price", null));
            rates.put("requestCost", nonnegative(row, "request_price", BigDecimal.ZERO));
            rates.put("upstreamMultiplier", factor);
            ObjectNode model = model(id, row.path("provider_display").asText(row.path("provider_name").asText("MoaCode")), source, rates);
            if (imageModel(id)) model.put("type", "image");
            ObjectNode old = result.get(id);
            if (old != null && !old.path("rates").equals(rates)) throw new IllegalStateException("Ambiguous channel price");
            result.put(id, model);
        }
        return new ArrayList<ObjectNode>(result.values());
    }
    private BigDecimal nonnegative(JsonNode row, String key, BigDecimal fallback) {
        JsonNode value = row.path(key);
        if (value.isMissingNode() || value.isNull()) {
            if (fallback == null) throw new IllegalStateException("Missing price");
            return fallback;
        }
        BigDecimal price = new BigDecimal(value.asText());
        if (price.signum() < 0) throw new IllegalStateException("Negative price");
        return price;
    }
    private List<ObjectNode> fetchDeepSeek(AiProviderConfig p) throws Exception {
        JsonNode available = rows(mapper.readTree(get(base(p) + "/models", apiKey(p))), "models");
        Map<String, ObjectNode> rates = parseDeepSeek(get(DEEPSEEK_PRICES, null));
        List<ObjectNode> result = new ArrayList<ObjectNode>();
        for (JsonNode row : available) {
            String id = row.path("id").asText("");
            ObjectNode price = rates.get(id);
            if (price == null) throw new IllegalStateException("Model has no documented price");
            result.add(model(id, "DeepSeek", DEEPSEEK_PRICES, price));
        }
        return result;
    }
    /** Expand rowspan/colspan so every price stays attached to its actual model column. */
    public Map<String, ObjectNode> parseDeepSeek(String html) {
        Element table = Jsoup.parse(html).select("table").stream().filter(t -> t.text().contains("deepseek-")).findFirst()
                .orElseThrow(() -> new IllegalStateException("Missing DeepSeek price table"));
        List<List<String>> grid = new ArrayList<List<String>>();
        int y = 0;
        for (Element tr : table.select("tr")) {
            while (grid.size() <= y) grid.add(new ArrayList<String>());
            int x = 0;
            for (Element cell : tr.select("th,td")) {
                while (x < grid.get(y).size() && grid.get(y).get(x) != null) x++;
                Element clean = cell.clone(); clean.select("sup").remove();
                String text = clean.text().trim();
                int height = span(cell.attr("rowspan")), width = span(cell.attr("colspan"));
                for (int dy = 0; dy < height; dy++) {
                    while (grid.size() <= y + dy) grid.add(new ArrayList<String>());
                    List<String> line = grid.get(y + dy);
                    while (line.size() < x + width) line.add(null);
                    for (int dx = 0; dx < width; dx++) line.set(x + dx, text);
                }
                x += width;
            }
            y++;
        }
        Map<String, ObjectNode> result = new LinkedHashMap<String, ObjectNode>();
        for (List<String> header : grid) for (int col = 0; col < header.size(); col++) {
            String id = header.get(col);
            if (id == null || !id.matches("deepseek-[a-z0-9.-]+")) continue;
            ObjectNode rate = mapper.createObjectNode();
            rate.put("currency", "CNY"); rate.put("unit", "1M tokens"); rate.put("requestCost", BigDecimal.ZERO);
            ObjectNode tariffs = mapper.createObjectNode();
            for (List<String> line : grid) {
                if (line.size() <= col) continue;
                String label = String.join(" ", line.subList(0, col)).toLowerCase(Locale.ROOT);
                if (!label.contains("价格") && !label.contains("pricing")) continue;
                String key = label.contains("输出") || label.contains("output") ? "completion"
                        : label.contains("未命中") || label.contains("miss") ? "prompt"
                        : label.contains("命中") || label.contains("hit") ? "cacheHit" : null;
                if (key == null) continue;
                Matcher amount = Pattern.compile("([0-9]+(?:\\.[0-9]+)?)元").matcher(line.get(col));
                if (!amount.find()) throw new IllegalStateException("Invalid CNY price");
                BigDecimal value = new BigDecimal(amount.group(1));
                String tariff = label.contains("高峰") ? "peak" : label.contains("空闲") ? "off_peak" : "standard";
                ObjectNode variant = tariffs.has(tariff) ? (ObjectNode) tariffs.get(tariff) : mapper.createObjectNode();
                variant.put(key, value); tariffs.set(tariff, variant);
                // Internal points use the lowest published tariff: no holiday/schedule guesswork or overcharging.
                if (!rate.has(key) || value.compareTo(rate.get(key).decimalValue()) < 0) rate.put(key, value);
            }
            if (!rate.has("prompt") || !rate.has("completion") || !rate.has("cacheHit")) throw new IllegalStateException("Incomplete price table");
            rate.set("tariffs", tariffs);
            rate.put("ratePolicy", tariffs.size() > 1 ? "lowest_published" : "standard");
            result.put(id, rate);
        }
        if (result.isEmpty()) throw new IllegalStateException("Empty price table");
        return result;
    }
    private int span(String value) { return value.isEmpty() ? 1 : Math.max(1, Math.min(100, Integer.parseInt(value))); }
    private ObjectNode model(String id, String owner, String source, ObjectNode rates) {
        ObjectNode model = mapper.createObjectNode();
        model.put("id", id); model.put("type", "chat"); model.put("owned_by", owner); model.put("source", source);
        model.set("rates", rates); return model;
    }
}

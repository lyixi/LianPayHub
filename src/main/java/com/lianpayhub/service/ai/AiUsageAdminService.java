package com.lianpayhub.service.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AiUsageAdminService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private static final String LEDGER = " FROM ai_point_ledger l";
    private static final String SEARCH_JOINS = LEDGER + " LEFT JOIN user_info u ON u.id=l.user_id"
            + " LEFT JOIN ai_provider_config p ON p.id=l.platform_id";
    private static final String JOINS = SEARCH_JOINS + " LEFT JOIN app_info a ON a.app_id=l.app_id ";
    private static final String COLUMNS = "SELECT l.id,l.user_id AS userId,COALESCE(NULLIF(u.nickname,''),NULLIF(u.username,''),u.mobile) AS userName,"
            + "u.mobile,l.app_id AS appId,a.app_name AS appName,l.platform_id AS platformId,p.display_name AS platformName,"
            + "p.provider_code AS providerCode,l.operation_id AS operation,l.feature_path AS feature,"
            + "COALESCE(l.feature_label,l.operation_id) AS featureName,l.model_name AS model,l.request_key AS requestId,"
            + "-l.delta_points AS pointsCharged,l.balance_after AS balanceAfter,l.ace_credits AS aceCredits,l.multiplier,l.created_at AS createdAt";
    public AiUsageAdminService(JdbcTemplate jdbc, ObjectMapper mapper) { this.jdbc = jdbc; this.mapper = mapper; }

    public Map<String, Object> list(String query, Long platformId, String appId, int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (query != null && query.length() > 100)
                || (appId != null && appId.length() > 64)) throw new BusinessException(ErrorCode.BAD_REQUEST, "查询参数无效，分页大小为 1-100");
        StringBuilder where = new StringBuilder(" WHERE l.entry_type='CONSUME'");
        List<Object> params = new ArrayList<Object>();
        if (platformId != null) { where.append(" AND l.platform_id=?"); params.add(platformId); }
        if (appId != null && !appId.trim().isEmpty()) { where.append(" AND l.app_id=?"); params.add(appId.trim()); }
        boolean searching = query != null && !query.trim().isEmpty();
        if (searching) {
            String q = "%" + query.trim().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
            where.append(" AND (u.nickname LIKE ? ESCAPE '!' OR u.username LIKE ? ESCAPE '!' OR u.mobile LIKE ? ESCAPE '!'"
                    + " OR l.model_name LIKE ? ESCAPE '!' OR l.request_key LIKE ? ESCAPE '!' OR p.display_name LIKE ? ESCAPE '!'"
                    + " OR p.provider_code LIKE ? ESCAPE '!' OR CAST(l.user_id AS CHAR) LIKE ? ESCAPE '!'"
                    + " OR l.feature_path LIKE ? ESCAPE '!' OR l.feature_label LIKE ? ESCAPE '!')");
            for (int i = 0; i < 10; i++) params.add(q);
        }
        Map<String, Object> totals = jdbc.queryForMap(
                "SELECT COUNT(*) AS totalElements,COALESCE(SUM(-l.delta_points),0) AS totalPoints"
                        + (searching ? SEARCH_JOINS : LEDGER) + where, params.toArray());
        long total = ((Number) totals.get("totalElements")).longValue();
        BigDecimal sum = new BigDecimal(totals.get("totalPoints").toString());
        List<Object> paged = new ArrayList<Object>(params); paged.add(size); paged.add((long) page * size);
        List<Map<String, Object>> rows = jdbc.queryForList(COLUMNS + JOINS + where + " ORDER BY l.id DESC LIMIT ? OFFSET ?", paged.toArray());
        for (Map<String, Object> row : rows) normalizeTime(row);
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("content", rows); result.put("number", page); result.put("size", size);
        result.put("totalElements", total); result.put("totalPages", (total + size - 1) / size); result.put("totalPoints", sum);
        return result;
    }

    public Map<String, Object> detail(Long id) {
        List<Map<String, Object>> rows = jdbc.queryForList(COLUMNS + ",r.result_json AS resultJson" + JOINS
                + " LEFT JOIN ai_chat_request r ON r.request_id=l.request_key AND r.user_id=l.user_id AND r.app_id=l.app_id"
                + " WHERE l.id=? AND l.entry_type='CONSUME'", id);
        if (rows.isEmpty()) throw new BusinessException(ErrorCode.NOT_FOUND, "AI 消耗记录不存在");
        Map<String, Object> row = rows.get(0); Object resultJson = row.remove("resultJson"); normalizeTime(row);
        Map<String, Object> usage = new LinkedHashMap<String, Object>(), billing = new LinkedHashMap<String, Object>();
        if (resultJson != null) try {
            JsonNode result = mapper.readTree(resultJson.toString());
            for (String key : new String[] {"prompt_tokens", "completion_tokens", "input_tokens", "output_tokens", "total_tokens",
                    "prompt_cache_hit_tokens", "prompt_cache_miss_tokens", "cache_read_input_tokens",
                    "cache_creation_input_tokens", "prompt_tokens_details", "input_tokens_details",
                    "output_tokens_details", "completion_tokens_details"})
                if (result.path("usage").has(key)) usage.put(key, mapper.convertValue(result.path("usage").get(key), Object.class));
            JsonNode charge = result.path("billing").isObject() ? result.path("billing") : result.path("_billing");
            for (String key : new String[] {"costAmount", "costCurrency", "currencyToPoints", "billingMultiplier",
                    "priceSnapshot", "aceCredits", "multiplier", "unit", "inputTokens", "outputTokens",
                    "cacheReadTokens", "cacheWriteTokens"})
                if (charge.hasNonNull(key)) billing.put(key, mapper.convertValue(charge.get(key), Object.class));
            if (result.path("providerRequestId").isTextual()) row.put("providerRequestId", result.get("providerRequestId").asText());
        } catch (java.io.IOException ignored) { }
        row.put("usage", usage); row.put("billing", billing); return row;
    }

    public List<Map<String, Object>> featureTotals(String appId, String feature) {
        AiUsageFeatures.validate(feature);
        List<Object> parameters = new ArrayList<Object>();
        parameters.add(appId);
        String condition = "";
        if (feature != null) {
            condition = " AND (feature_path=? OR LEFT(feature_path,CHAR_LENGTH(?)+1)=CONCAT(?,'/'))";
            parameters.add(feature);
            parameters.add(feature);
            parameters.add(feature);
        }
        return jdbc.queryForList("SELECT MIN(feature_path) AS feature, COUNT(*) AS requests,"
                + " SUM(-delta_points) AS pointsCharged FROM ai_point_ledger"
                + " WHERE entry_type='CONSUME' AND app_id=? AND feature_path IS NOT NULL" + condition
                + " GROUP BY BINARY feature_path ORDER BY pointsCharged DESC, feature LIMIT 1000", parameters.toArray());
    }
    private void normalizeTime(Map<String, Object> row) {
        Object value = row.get("createdAt");
        if (value instanceof Timestamp) row.put("createdAt", ((Timestamp) value).toLocalDateTime());
    }
}

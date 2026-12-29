package com.lianpayhub.service.ai;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.AiProviderConfig;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

@Service
public class AceDataBalanceService {
    static final String APPLICATION_ID = "balanceApplicationId";
    public static final String PLATFORM_TOKEN = "platformToken";
    private static final String APPLICATION_URL = "https://platform.acedata.cloud/api/v1/applications/";
    private final ObjectMapper mapper;
    private final RestTemplate client;

    public AceDataBalanceService(ObjectMapper mapper) {
        this.mapper = mapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory() {
            @Override
            protected void prepareConnection(HttpURLConnection connection, String method) throws IOException {
                super.prepareConnection(connection, method);
                connection.setInstanceFollowRedirects(false);
            }
        };
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(10000);
        this.client = new RestTemplate(factory);
    }

    static String validateApplicationId(String id) {
        if (!id.matches("(?i)[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "ACE Application ID 必须是 UUID");
        }
        return id;
    }

    public Map<String, Object> accountBalance(AiProviderConfig config) {
        try {
            String id = readSettings(config.getConfigJson()).path(APPLICATION_ID).asText("").trim();
            String token = readSettings(config.getCredentialJson()).path(PLATFORM_TOKEN).asText("").trim();
            if (id.isEmpty() || token.isEmpty()) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "请在 AI 平台配置中填写 ACE Application ID 和账户令牌");
            }
            HttpHeaders headers = new HttpHeaders();
            headers.setAccept(Collections.singletonList(MediaType.APPLICATION_JSON));
            headers.setBearerAuth(token);
            ResponseEntity<String> response = client.exchange(APPLICATION_URL + validateApplicationId(id),
                    HttpMethod.GET, new HttpEntity<Void>(headers), String.class);
            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                throw new BusinessException(ErrorCode.SERVER_ERROR, "ACE Data 返回了无效的余额响应");
            }
            JsonNode application = mapper.reader()
                    .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).readTree(response.getBody());
            return balanceResult(config, id, application);
        } catch (HttpStatusCodeException ex) {
            switch (ex.getStatusCode().value()) {
                case 401: throw new BusinessException(ErrorCode.BAD_REQUEST, "ACE Data 账户令牌无效或已失效");
                case 403: throw new BusinessException(ErrorCode.BAD_REQUEST, "ACE Data 账户令牌无权查看此 Application");
                case 404: throw new BusinessException(ErrorCode.BAD_REQUEST, "ACE Data 找不到此 Application，请检查 Application ID");
                case 429: throw new BusinessException(ErrorCode.SERVER_ERROR, "ACE Data 余额查询受限，请稍后刷新");
                default: throw new BusinessException(ErrorCode.SERVER_ERROR, "ACE Data 余额查询失败（HTTP " + ex.getStatusCode().value() + "）");
            }
        } catch (RestClientException ex) {
            throw new BusinessException(ErrorCode.SERVER_ERROR, "ACE Data 余额查询连接失败或超时");
        } catch (IOException ex) {
            throw new BusinessException(ErrorCode.SERVER_ERROR, "ACE Data 余额配置或响应无法解析");
        }
    }

    private JsonNode readSettings(String json) throws IOException {
        return mapper.readTree(json == null || json.trim().isEmpty() ? "{}" : json);
    }

    private Map<String, Object> balanceResult(AiProviderConfig config, String id, JsonNode application) {
        JsonNode remaining = application.path("remaining_amount");
        if (!id.equalsIgnoreCase(application.path("id").asText())
                || (!remaining.isNull() && !remaining.isNumber())) {
            throw new BusinessException(ErrorCode.SERVER_ERROR, "ACE Data 返回了无效的余额响应");
        }
        JsonNode used = application.path("used_amount");
        JsonNode service = application.path("service");
        boolean global = "Global".equals(application.path("scope").asText());
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("applicationId", id);
        summary.put("serviceName", service.path("title").asText(global ? "通用余额" : null));
        summary.put("usedAmount", used.isNumber() ? used.decimalValue().toPlainString() : null);
        summary.put("disabled", application.path("disabled").asBoolean());
        summary.put("allowOverdraft", application.path("allow_overdraft").asBoolean());
        summary.put("expiresAt", application.path("expired_at").asText(null));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("providerCode", config.getProviderCode());
        result.put("availableBalance", remaining.isNumber() ? remaining.decimalValue().toPlainString() : null);
        result.put("currencyUnit", service.path("unit").asText(global ? "Credit" : null));
        result.put("balanceSummary", summary);
        result.put("fetchedAt", System.currentTimeMillis());
        return result;
    }
}

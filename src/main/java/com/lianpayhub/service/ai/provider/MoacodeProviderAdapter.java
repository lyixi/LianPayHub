package com.lianpayhub.service.ai.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.service.ai.AiChatResult;
import com.lianpayhub.web.api.AiChatRequest;
import java.util.*;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

@Component
public class MoacodeProviderAdapter implements AiProviderAdapter {
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public MoacodeProviderAdapter() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory() {
            @Override protected void prepareConnection(java.net.HttpURLConnection connection, String method) throws java.io.IOException {
                super.prepareConnection(connection, method); connection.setInstanceFollowRedirects(false);
            }
        };
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(120000);
        restTemplate = new RestTemplate(factory);
    }
    @Override public String providerCode() { return "moacode"; }
    @Override public boolean supports(String code) { return "moacode".equalsIgnoreCase(code); }

    @Override
    public AiChatResult chat(AiProviderConfig config, String apiKey, String model,
                             String message, boolean stream, String imageUrl) {
        return chat(config, apiKey, model, message, stream, imageUrl, null);
    }

    @Override
    public AiChatResult chat(AiProviderConfig config, String apiKey, String model, AiChatRequest request) {
        return chat(config, apiKey, model, request.message(), request.stream(), request.imageUrl(), request);
    }

    private AiChatResult chat(AiProviderConfig config, String apiKey, String model,
                              String message, boolean stream, String imageUrl, AiChatRequest request) {
        boolean jsonObject = request != null && request.getResponseFormat() != null;
        if (apiKey == null || apiKey.trim().isEmpty())
            throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "MoaCode 未配置 API Key");
        if (stream) throw new BusinessException(ErrorCode.BAD_REQUEST, "统一聊天接口暂不支持流式返回");
        try {
            JsonNode options = objectMapper.readTree(config.getConfigJson() == null ? "{}" : config.getConfigJson());
            String safeModel = model == null || model.trim().isEmpty()
                    ? options.path("defaultModel").asText("") : model.trim();
            if (safeModel.isEmpty()) safeModel = "gpt-6.2-sol";
            String family = MoacodeEndpoints.family(safeModel);
            String path = MoacodeEndpoints.path(options, family);
            boolean claude = "claude".equals(family);
            boolean gemini = "gemini".equals(family);
            boolean responses = "gpt".equals(family) && path.endsWith("/responses");
            if (request != null && !"gpt".equals(family))
                throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "所请求的聊天参数需要 MoaCode GPT");
            if (gemini && !safeModel.matches("[A-Za-z0-9._-]+"))
                throw new BusinessException(ErrorCode.BAD_REQUEST, "Gemini 模型名称格式错误");
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set(HttpHeaders.USER_AGENT, "Mozilla/5.0");
            String token = apiKey.trim().replaceFirst("(?i)^Bearer\\s+", "").trim();
            headers.setBearerAuth(token);
            if (claude) { headers.set("x-api-key", token); headers.set("anthropic-version", "2023-06-01"); }
            if (gemini) headers.set("x-goog-api-key", token);
            Map<String, Object> body = new LinkedHashMap<String, Object>();
            if (gemini) body.put("contents", geminiContents(message, imageUrl));
            else {
                body.put("model", safeModel);
                body.put("stream", false);
                body.put(responses ? "input" : "messages", claude ? claudeMessages(message, imageUrl) : messages(message, imageUrl, responses));
                if (claude) body.put("max_tokens", 1024);
            }
            if (request != null && request.getMessages() != null) {
                body.put(responses ? "input" : "messages", request.getMessages());
            }
            if (request != null && request.getMaxCompletionTokens() != null) {
                body.put(responses ? "max_output_tokens" : "max_completion_tokens", request.getMaxCompletionTokens());
            }
            if (jsonObject) applyResponseFormat(body, request.getResponseFormat(), responses);
            String base = config.getBaseUrl();
            if (base == null || base.trim().isEmpty())
                throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "MoaCode 未配置 Base URL");
            base = base.trim().replaceAll("/+$", "").replaceAll("(?i)/v1$", "");
            ResponseEntity<String> response = restTemplate.exchange(base + path.replace("{model}", safeModel),
                    HttpMethod.POST, new HttpEntity<Map<String, Object>>(body, headers), String.class);
            JsonNode root = objectMapper.readTree(response.getBody());
            if (jsonObject && responses && root != null && !"completed".equals(root.path("status").asText()))
                throw new BusinessException(ErrorCode.AI_INVALID_JSON_OUTPUT);
            if (root == null || root.hasNonNull("error") || responses && !"completed".equals(root.path("status").asText("completed")))
                throw new BusinessException(ErrorCode.SERVER_ERROR, "MoaCode 未返回完整回复");
            if (gemini) return geminiResult(safeModel, root);
            String content;
            if (claude) {
                StringBuilder text = new StringBuilder();
                for (JsonNode part : root.path("content")) if ("text".equals(part.path("type").asText())) text.append(part.path("text").asText(""));
                content = text.toString();
            } else if (responses) {
                StringBuilder text = new StringBuilder();
                for (JsonNode output : root.path("output")) {
                    if (!"message".equals(output.path("type").asText())) continue;
                    for (JsonNode part : output.path("content")) {
                        if (jsonObject && "refusal".equals(part.path("type").asText()))
                            throw new BusinessException(ErrorCode.AI_INVALID_JSON_OUTPUT);
                        if ("output_text".equals(part.path("type").asText())) text.append(part.path("text").asText(""));
                    }
                }
                content = text.length() == 0 ? root.path("output_text").asText("") : text.toString();
            } else {
                JsonNode choice = root.path("choices").path(0);
                if (jsonObject && (!"stop".equals(choice.path("finish_reason").asText())
                        || choice.path("message").hasNonNull("refusal")))
                    throw new BusinessException(ErrorCode.AI_INVALID_JSON_OUTPUT);
                content = choice.path("message").path("content").asText("");
            }
            if (jsonObject) validateJsonObject(content);
            if (content.trim().isEmpty()) throw new BusinessException(ErrorCode.SERVER_ERROR, "MoaCode 未返回文本回复");
            if (!root.path("usage").isObject()) throw new BusinessException(ErrorCode.SERVER_ERROR, "MoaCode 响应缺少用量");
            Map<String, Object> usage = objectMapper.convertValue(root.path("usage"), Map.class);
            if (claude) {
                long input = root.path("usage").path("input_tokens").asLong(-1);
                long output = root.path("usage").path("output_tokens").asLong(-1);
                if (input < 0 || output < 0) throw new BusinessException(ErrorCode.SERVER_ERROR, "MoaCode 响应缺少用量");
                usage.put("prompt_tokens", input + root.path("usage").path("cache_read_input_tokens").asLong(0)
                        + root.path("usage").path("cache_creation_input_tokens").asLong(0));
                usage.put("completion_tokens", output);
            } else if (responses) {
                if (usage.containsKey("input_tokens")) usage.put("prompt_tokens", usage.get("input_tokens"));
                if (usage.containsKey("output_tokens")) usage.put("completion_tokens", usage.get("output_tokens"));
                if (usage.containsKey("input_tokens_details")) usage.put("prompt_tokens_details", usage.get("input_tokens_details"));
                if (usage.containsKey("output_tokens_details")) usage.put("completion_tokens_details", usage.get("output_tokens_details"));
            }
            return new AiChatResult(providerCode(), safeModel, false, content, root.path("id").asText(null), usage);
        } catch (BusinessException ex) { throw ex;
        } catch (HttpStatusCodeException ex) {
            if (ex.getRawStatusCode() == 429) throw new BusinessException(ErrorCode.AI_RATE_LIMITED);
            if (ex.getRawStatusCode() == 400 || ex.getRawStatusCode() == 404 || ex.getRawStatusCode() == 401 || ex.getRawStatusCode() == 403)
                throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "MoaCode 模型、协议或凭据不可用");
            throw new BusinessException(ErrorCode.SERVER_ERROR, "MoaCode 调用失败");
        } catch (Exception ex) { throw new BusinessException(ErrorCode.SERVER_ERROR, "MoaCode 调用失败"); }
    }

    private void applyResponseFormat(Map<String, Object> body, AiChatRequest.ResponseFormat format, boolean responses) {
        Map<String, Object> upstream = new LinkedHashMap<>();
        upstream.put("type", format.type);
        if ("json_schema".equals(format.type)) {
            AiChatRequest.StructuredOutput schema = format.jsonSchema;
            Map<String, Object> fields = new LinkedHashMap<>();
            fields.put("name", schema.name);
            fields.put("schema", schema.schema);
            fields.put("strict", schema.strict == null || schema.strict);
            if (schema.description != null) fields.put("description", schema.description);
            if (responses) upstream.putAll(fields);
            else upstream.put("json_schema", fields);
        } else if (responses) {
            body.put("instructions", "Return a single valid JSON object.");
        }
        if (responses) body.put("text", Collections.singletonMap("format", upstream));
        else body.put("response_format", upstream);
    }

    private void validateJsonObject(String content) {
        try {
            JsonNode parsed = objectMapper.reader()
                    .with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .with(com.fasterxml.jackson.core.JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                    .readTree(content);
            if (parsed != null && parsed.isObject()) return;
        } catch (java.io.IOException ignored) {
            // Keep upstream content out of client errors.
        }
        throw new BusinessException(ErrorCode.AI_INVALID_JSON_OUTPUT);
    }

    public AiChatResult generateImage(AiProviderConfig config, String apiKey, String model, String prompt, String image) {
        if (!model.matches("gemini-[A-Za-z0-9._-]+"))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Gemini 模型名称格式错误");
        try {
            JsonNode options = objectMapper.readTree(config.getConfigJson() == null ? "{}" : config.getConfigJson());
            String path = MoacodeEndpoints.path(options, "gemini").replace("{model}", model);
            String base = config.getBaseUrl().trim().replaceAll("/+$", "").replaceAll("(?i)/v1$", "");
            String token = apiKey.trim().replaceFirst("(?i)^Bearer\\s+", "").trim();
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set(HttpHeaders.USER_AGENT, "Mozilla/5.0");
            headers.setBearerAuth(token);
            headers.set("x-goog-api-key", token);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("contents", geminiContents(prompt, image));
            body.put("generationConfig", Collections.singletonMap("responseModalities", Arrays.asList("TEXT", "IMAGE")));
            JsonNode root = objectMapper.readTree(restTemplate.exchange(base + path, HttpMethod.POST,
                    new HttpEntity<>(body, headers), String.class).getBody());
            JsonNode candidate = root.path("candidates").path(0);
            if ("STOP".equals(candidate.path("finishReason").asText()) && !root.path("promptFeedback").hasNonNull("blockReason")) {
                for (JsonNode part : candidate.path("content").path("parts")) {
                    JsonNode data = part.path("inlineData");
                    String mime = data.path("mimeType").asText();
                    String encoded = data.path("data").asText();
                    if (!part.path("thought").asBoolean() && mime.matches("image/(png|jpeg|webp)")
                            && !encoded.isEmpty() && encoded.length() <= 8000000) {
                        Base64.getDecoder().decode(encoded);
                        return new AiChatResult(providerCode(), model, false, "data:" + mime + ";base64," + encoded,
                                root.path("responseId").asText(null), geminiUsage(root));
                    }
                }
            }
            throw new BusinessException(ErrorCode.SERVER_ERROR, "MoaCode 未返回完整图像");
        } catch (BusinessException ex) {
            throw ex;
        } catch (HttpStatusCodeException ex) {
            if (ex.getRawStatusCode() == 429) throw new BusinessException(ErrorCode.AI_RATE_LIMITED);
            throw new BusinessException(ErrorCode.SERVER_ERROR, "MoaCode 图像调用失败");
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.SERVER_ERROR, "MoaCode 图像调用失败");
        }
    }

    private List<Object> geminiContents(String message, String imageUrl) {
        List<Object> parts = new ArrayList<Object>();
        parts.add(Collections.singletonMap("text", message == null ? "" : message));
        if (imageUrl != null && !imageUrl.trim().isEmpty()) {
            imageUrl = imageUrl.trim();
            Map<String, Object> data = new LinkedHashMap<String, Object>();
            if (imageUrl.startsWith("data:")) {
                int comma = imageUrl.indexOf(',');
                if (comma < 0 || !imageUrl.substring(0, comma).matches("data:image/(png|jpeg|gif|webp);base64"))
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "Gemini 图片 data URL 格式错误");
                String encoded = imageUrl.substring(comma + 1);
                try {
                    if (Base64.getDecoder().decode(encoded).length == 0) throw new IllegalArgumentException();
                } catch (IllegalArgumentException ex) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "Gemini 图片 Base64 格式错误");
                }
                data.put("mimeType", imageUrl.substring(5, imageUrl.indexOf(';')));
                data.put("data", encoded);
                parts.add(Collections.singletonMap("inlineData", data));
            } else {
                // Forward the reference; never fetch arbitrary client URLs from this server.
                data.put("fileUri", imageUrl);
                parts.add(Collections.singletonMap("fileData", data));
            }
        }
        Map<String, Object> content = new LinkedHashMap<String, Object>();
        content.put("role", "user"); content.put("parts", parts);
        return Collections.<Object>singletonList(content);
    }

    private AiChatResult geminiResult(String model, JsonNode root) {
        JsonNode candidate = root.path("candidates").path(0);
        if (!"STOP".equals(candidate.path("finishReason").asText()) || root.path("promptFeedback").hasNonNull("blockReason"))
            throw new BusinessException(ErrorCode.SERVER_ERROR, "MoaCode 未返回完整回复");
        StringBuilder text = new StringBuilder();
        for (JsonNode part : candidate.path("content").path("parts"))
            if (!part.path("thought").asBoolean(false) && part.path("text").isTextual()) text.append(part.path("text").asText());
        if (text.toString().trim().isEmpty()) throw new BusinessException(ErrorCode.SERVER_ERROR, "MoaCode 未返回文本回复");
        return new AiChatResult(providerCode(), model, false, text.toString(), root.path("responseId").asText(null), geminiUsage(root));
    }

    private Map<String, Object> geminiUsage(JsonNode root) {
        JsonNode metadata = root.path("usageMetadata");
        long input = geminiTokens(metadata, "promptTokenCount", true);
        long output = geminiTokens(metadata, "candidatesTokenCount", true);
        long thoughts = geminiTokens(metadata, "thoughtsTokenCount", false);
        long cached = geminiTokens(metadata, "cachedContentTokenCount", false);
        if (cached > input || output > Long.MAX_VALUE - thoughts || input > Long.MAX_VALUE - output - thoughts)
            throw new BusinessException(ErrorCode.SERVER_ERROR, "MoaCode 响应用量无效");
        Map<String, Object> usage = objectMapper.convertValue(metadata, Map.class);
        usage.put("prompt_tokens", input);
        // Gemini reports thinking separately from candidate output; both are billable output.
        usage.put("completion_tokens", output + thoughts);
        usage.put("total_tokens", input + output + thoughts);
        usage.put("prompt_tokens_details", Collections.singletonMap("cached_tokens", cached));
        usage.put("completion_tokens_details", Collections.singletonMap("reasoning_tokens", thoughts));
        return usage;
    }

    private long geminiTokens(JsonNode usage, String field, boolean required) {
        JsonNode value = usage.path(field);
        if (value.isMissingNode() && !required) return 0;
        if (!value.isIntegralNumber() || !value.canConvertToLong() || value.longValue() < 0)
            throw new BusinessException(ErrorCode.SERVER_ERROR, "MoaCode 响应缺少有效用量");
        return value.longValue();
    }

    private List<Object> claudeMessages(String message, String imageUrl) {
        Map<String, Object> msg = new LinkedHashMap<String, Object>();
        msg.put("role", "user");
        if (imageUrl == null || imageUrl.trim().isEmpty()) msg.put("content", message);
        else {
            List<Object> content = new ArrayList<Object>();
            Map<String, Object> text = new LinkedHashMap<String, Object>();
            text.put("type", "text"); text.put("text", message); content.add(text);
            Map<String, Object> source = new LinkedHashMap<String, Object>();
            if (imageUrl.startsWith("data:")) {
                int comma = imageUrl.indexOf(',');
                if (comma < 0 || !imageUrl.substring(0, comma).matches("data:image/(png|jpeg|gif|webp);base64"))
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "Claude 图片 data URL 格式错误");
                source.put("type", "base64"); source.put("media_type", imageUrl.substring(5, imageUrl.indexOf(';')));
                source.put("data", imageUrl.substring(comma + 1));
            } else { source.put("type", "url"); source.put("url", imageUrl.trim()); }
            Map<String, Object> image = new LinkedHashMap<String, Object>();
            image.put("type", "image"); image.put("source", source); content.add(image); msg.put("content", content);
        }
        return Collections.<Object>singletonList(msg);
    }

    private List<Object> messages(String message, String imageUrl, boolean responses) {
        Map<String, Object> msg = new LinkedHashMap<String, Object>();
        msg.put("role", "user");
        if (imageUrl == null || imageUrl.trim().isEmpty()) msg.put("content", message == null ? "" : message);
        else {
            List<Object> content = new ArrayList<Object>();
            Map<String, Object> text = new LinkedHashMap<String, Object>();
            text.put("type", responses ? "input_text" : "text"); text.put("text", message == null ? "" : message); content.add(text);
            Map<String, Object> image = new LinkedHashMap<String, Object>();
            image.put("type", responses ? "input_image" : "image_url");
            image.put("image_url", responses ? imageUrl.trim() : Collections.singletonMap("url", imageUrl.trim()));
            content.add(image); msg.put("content", content);
        }
        return Collections.<Object>singletonList(msg);
    }
}

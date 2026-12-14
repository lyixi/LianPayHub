package com.lianpayhub.service.ai;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.AppAiProviderSetting;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.domain.platform.AppPlatformPolicy;
import com.lianpayhub.domain.platform.PlatformConfigCategory;
import com.lianpayhub.repository.AiProviderConfigRepository;
import com.lianpayhub.repository.AppAiProviderSettingRepository;
import com.lianpayhub.service.ai.provider.AiProviderRegistry;
import com.lianpayhub.service.platform.AppPlatformPolicyService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiGatewayService {
    private final AppAiProviderSettingRepository appAiProviderSettingRepository;
    private final AiProviderConfigRepository aiProviderConfigRepository;
    private final AiProviderRegistry aiProviderRegistry;
    private final AppPlatformPolicyService appPlatformPolicyService;
    private final AceDataService aceDataService;
    private final AiPointService aiPointService;
    private final ObjectMapper objectMapper;

    public AiGatewayService(AppAiProviderSettingRepository appAiProviderSettingRepository,
                            AiProviderConfigRepository aiProviderConfigRepository,
                            AiProviderRegistry aiProviderRegistry,
                            AppPlatformPolicyService appPlatformPolicyService, AceDataService aceDataService,
                            AiPointService aiPointService, ObjectMapper objectMapper) {
        this.appAiProviderSettingRepository = appAiProviderSettingRepository;
        this.aiProviderConfigRepository = aiProviderConfigRepository;
        this.aiProviderRegistry = aiProviderRegistry;
        this.appPlatformPolicyService = appPlatformPolicyService;
        this.aceDataService = aceDataService;
        this.aiPointService = aiPointService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public AiChatResult chat(Long userId, String appId, String providerCode, Long platformId, String model, String message, boolean stream, String imageUrl,
                             String requestId, com.lianpayhub.web.api.AiChatRequest request) {
        AppAiProviderSetting setting = resolveSetting(appId, providerCode, platformId);
        AiProviderConfig provider = resolvePlatform(setting)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "AI平台不存在"));
        if (!provider.isEnabled()) throw new BusinessException(ErrorCode.CONFLICT, "AI平台已停用");
        boolean extended = request.getResponseFormat() != null || request.getMessages() != null
                || request.getMaxCompletionTokens() != null;
        if (extended && !"moacode".equalsIgnoreCase(provider.getProviderCode())
                && !"deepseek".equalsIgnoreCase(provider.getProviderCode()))
            throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "当前平台不支持所请求的聊天参数");
        String apiKey = platformApiKey(provider);
        if ("acedata".equalsIgnoreCase(provider.getProviderCode())) {
            java.util.Map<String, Object> parameters = new java.util.LinkedHashMap<String, Object>();
            parameters.put("model", model);
            parameters.put("messages", chatMessages(message, imageUrl));
            parameters.put("stream", false);
            Object charged = aiPointService.executeAce(userId, appId, provider, "openai-chat-completions", parameters, requestId,
                    () -> aiProviderRegistry.require(provider.getProviderCode())
                            .chat(provider, apiKey, model, message, stream, imageUrl));
            if (charged instanceof java.util.Map) {
                java.util.Map<?, ?> response = (java.util.Map<?, ?>) charged;
                return new AiChatResult((AiChatResult) response.get("result"), requestId,
                        (java.util.Map<String, Object>) response.get("_billing"));
            }
            return new AiChatResult((AiChatResult) charged, requestId, null);
        }
        if ("api2d".equalsIgnoreCase(provider.getProviderCode())
                || "compatible".equalsIgnoreCase(provider.getProviderCode())
                || ProviderModelCatalogService.managed(provider.getProviderCode())) {
            com.lianpayhub.service.ai.provider.AiProviderAdapter adapter = aiProviderRegistry.require(provider.getProviderCode());
            String input = request.getMessages() == null ? message : request.getMessages().stream()
                    .map(item -> item.content).collect(java.util.stream.Collectors.joining("\n"));
            return aiPointService.executeTokenPricedChat(userId, appId, provider, model, input, requestId,
                    () -> extended ? adapter.chat(provider, apiKey, model, request, requestId)
                            : adapter.chat(provider, apiKey, model, message, stream, imageUrl));
        }
        return new AiChatResult(aiProviderRegistry.require(provider.getProviderCode())
                .chat(provider, apiKey, model, message, stream, imageUrl), requestId, null);
    }

    @Transactional
    public Object aceData(Long userId, String appId, Long platformId, String operation, java.util.Map<String, Object> parameters, String feature) {
        return aceData(userId, appId, platformId, operation, parameters, feature, java.util.UUID.randomUUID().toString());
    }

    @Transactional
    public Object aceData(Long userId, String appId, Long platformId, String operation, java.util.Map<String, Object> parameters, String feature, String requestId) {
        AiUsageFeatures.validate(feature);
        AppAiProviderSetting setting = resolveSetting(appId, "acedata", platformId);
        AiProviderConfig provider = resolvePlatform(setting)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "ACE Data 平台不存在"));
        if (!provider.isEnabled())
            throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "AI 平台已停用");
        if ("moacode".equals(provider.getProviderCode()) && "image-generation".equals(operation))
            return moacodeImage(userId, appId, provider, parameters, feature, requestId);
        if (!"acedata".equals(provider.getProviderCode()))
            throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "该平台不支持 ACE Data 接口");
        Object result = aiPointService.executeAce(userId, appId, provider, operation, parameters, requestId,
                () -> aceDataService.invoke(provider, operation, parameters, null));
        aiPointService.classifyUsage(requestId, appId, feature);
        return result;
    }

    private Object moacodeImage(Long userId, String appId, AiProviderConfig provider,
            java.util.Map<String, Object> parameters, String feature, String requestId) {
        if (parameters == null || !(parameters.get("model") instanceof String) || !(parameters.get("prompt") instanceof String)
                || !java.util.Arrays.asList("model", "prompt", "image").containsAll(parameters.keySet()))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "图片请求需提供 model 和 prompt，可选 image");
        String model = ((String) parameters.get("model")).trim();
        String prompt = ((String) parameters.get("prompt")).trim();
        Object image = parameters.get("image");
        if (prompt.isEmpty() || prompt.length() > 32000 || (image != null
                && (!(image instanceof String) || !((String) image).startsWith("data:image/") || ((String) image).length() > 8000000)))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "提示词或图片格式无效");
        com.lianpayhub.service.ai.provider.MoacodeProviderAdapter adapter =
                (com.lianpayhub.service.ai.provider.MoacodeProviderAdapter) aiProviderRegistry.require("moacode");
        AiChatResult generated = aiPointService.executeTokenPricedGeneration(userId, appId, provider, model, prompt,
                requestId, "image", () -> adapter.generateImage(provider, platformApiKey(provider), model, prompt, (String) image));
        aiPointService.classifyUsage(requestId, appId, feature);
        java.util.Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("model", model);
        result.put("platformId", provider.getId());
        result.put("image", generated.getContent());
        result.put("usage", generated.getUsage());
        result.put("billing", generated.getBilling());
        return result;
    }

    private AppAiProviderSetting resolveSetting(String appId, String providerCode, Long platformId) {
        AppPlatformPolicy policy = appPlatformPolicyService.find(appId, PlatformConfigCategory.AI).orElse(null);
        if (policy != null && !policy.isEnabled()) {
            throw new BusinessException(ErrorCode.CONFLICT, "APP AI 策略已停用");
        }
        if (platformId != null) {
            return appAiProviderSettingRepository.findByAppIdOrderByIdAsc(appId).stream()
                    .filter(s -> platformId.equals(s.getAiProviderConfigId()) && s.isEnabled())
                    .findFirst().orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "APP 未启用该 AI 平台配置"));
        }
        String safeProviderCode = providerCode == null || providerCode.trim().isEmpty()
                ? null : providerCode.trim();
        java.util.List<AppAiProviderSetting> appSettings = appAiProviderSettingRepository.findByAppIdOrderByIdAsc(appId);
        if (safeProviderCode == null) {
            AppAiProviderSetting selectedDefault = appSettings.stream()
                    .filter(AppAiProviderSetting::isEnabled)
                    .filter(AppAiProviderSetting::isDefaultProvider)
                    .findFirst().orElse(null);
            if (selectedDefault != null) return selectedDefault;
            safeProviderCode = policy == null ? null : policy.getProviderCode();
        }
        if (safeProviderCode != null && !safeProviderCode.trim().isEmpty()) {
            final String selectedCode = safeProviderCode.trim();
            java.util.List<AppAiProviderSetting> matching = appSettings.stream()
                    .filter(s -> selectedCode.equals(s.getProviderCode()) && s.isEnabled())
                    .filter(s -> s.getAiProviderConfigId() == null ||
                            aiProviderConfigRepository.findById(s.getAiProviderConfigId())
                                    .map(p -> selectedCode.equals(p.getProviderCode())).orElse(false))
                    .collect(java.util.stream.Collectors.toList());
            return matching.stream().filter(AppAiProviderSetting::isDefaultProvider).findFirst()
                    .orElseGet(() -> matching.stream().findFirst()
                            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "APP 未启用该 AI 平台")));
        }
        return appSettings.stream()
                .filter(AppAiProviderSetting::isEnabled)
                .filter(AppAiProviderSetting::isDefaultProvider)
                .findFirst()
                .orElseGet(() -> appSettings.stream()
                        .filter(AppAiProviderSetting::isEnabled).findFirst()
                        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "APP 未配置可用 AI 平台")));
    }

    private java.util.Optional<AiProviderConfig> resolvePlatform(AppAiProviderSetting setting) {
        if (setting.getAiProviderConfigId() != null) return aiProviderConfigRepository.findById(setting.getAiProviderConfigId());
        return aiProviderConfigRepository.findFirstByProviderCodeOrderByIdAsc(setting.getProviderCode());
    }

    private String platformApiKey(AiProviderConfig provider) {
        try {
            JsonNode credentials = objectMapper.readTree(provider.getCredentialJson() == null ? "{}" : provider.getCredentialJson());
            for (String field : new String[] {"modelApiKey", "apiKey", "adminApiKey"}) {
                String value = credentials.path(field).asText("").trim();
                if (!value.isEmpty()) return value;
            }
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "AI 平台凭据格式错误");
        }
        throw new BusinessException(ErrorCode.BAD_REQUEST, "后台 AI 平台未配置模型 API Key");
    }

    private java.util.List<Object> chatMessages(String message, String imageUrl) {
        java.util.Map<String, Object> item = new java.util.LinkedHashMap<String, Object>();
        item.put("role", "user");
        if (imageUrl == null || imageUrl.trim().isEmpty()) {
            item.put("content", message);
        } else {
            java.util.List<Object> content = new java.util.ArrayList<Object>();
            java.util.Map<String, Object> text = new java.util.LinkedHashMap<String, Object>();
            text.put("type", "text");
            text.put("text", message);
            content.add(text);
            java.util.Map<String, Object> image = new java.util.LinkedHashMap<String, Object>();
            image.put("type", "image_url");
            image.put("image_url", java.util.Collections.singletonMap("url", imageUrl));
            content.add(image);
            item.put("content", content);
        }
        return java.util.Collections.<Object>singletonList(item);
    }

}

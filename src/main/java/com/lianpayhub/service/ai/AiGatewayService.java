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
                             String requestId) {
        AppAiProviderSetting setting = resolveSetting(appId, providerCode, platformId);
        AiProviderConfig provider = resolvePlatform(setting)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "AI平台不存在"));
        if (!provider.isEnabled()) throw new BusinessException(ErrorCode.CONFLICT, "AI平台已停用");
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
                || "compatible".equalsIgnoreCase(provider.getProviderCode())) {
            return aiPointService.executeTokenPricedChat(userId, appId, provider, model, message, requestId,
                    () -> aiProviderRegistry.require(provider.getProviderCode())
                            .chat(provider, apiKey, model, message, stream, imageUrl));
        }
        return new AiChatResult(aiProviderRegistry.require(provider.getProviderCode())
                .chat(provider, apiKey, model, message, stream, imageUrl), requestId, null);
    }

    @Transactional
    public Object aceData(Long userId, String appId, Long platformId, String operation, java.util.Map<String, Object> parameters) {
        AppAiProviderSetting setting = resolveSetting(appId, "acedata", platformId);
        AiProviderConfig provider = resolvePlatform(setting)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "ACE Data 平台不存在"));
        return aiPointService.executeAce(userId, appId, provider, operation, parameters,
                () -> aceDataService.invoke(provider, operation, parameters, null));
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
                .orElseGet(() -> appAiProviderSettingRepository.findByAppIdOrderByIdAsc(appId).stream()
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

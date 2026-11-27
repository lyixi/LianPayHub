package com.lianpayhub.service.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.domain.ai.AppAiProviderSetting;
import com.lianpayhub.domain.platform.AppPlatformPolicy;
import com.lianpayhub.domain.platform.PlatformConfigCategory;
import com.lianpayhub.domain.user.BindingStatus;
import com.lianpayhub.domain.user.UserAppBinding;
import com.lianpayhub.repository.AiProviderConfigRepository;
import com.lianpayhub.repository.AppAiProviderSettingRepository;
import com.lianpayhub.repository.UserAppBindingRepository;
import com.lianpayhub.service.platform.AppPlatformPolicyService;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiModelSelectionService {
    private final AppAiProviderSettingRepository settings;
    private final AiProviderConfigRepository platforms;
    private final UserAppBindingRepository bindings;
    private final AppPlatformPolicyService policies;
    private final AiModelCatalogService catalog;
    private final ObjectMapper mapper;

    public AiModelSelectionService(AppAiProviderSettingRepository settings, AiProviderConfigRepository platforms,
                                   UserAppBindingRepository bindings, AppPlatformPolicyService policies,
                                   AiModelCatalogService catalog, ObjectMapper mapper) {
        this.settings = settings;
        this.platforms = platforms;
        this.bindings = bindings;
        this.policies = policies;
        this.catalog = catalog;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public AiModelSelection describe(Long userId, String appId) {
        AppAiProviderSetting fallback = defaultSetting(appId);
        UserAppBinding binding = bindings.findByUserIdAndAppId(userId, appId).orElse(null);
        String preferred = binding == null ? null : binding.getPreferredAiModel();
        Long preferredPlatform = binding == null ? null : binding.getPreferredAiPlatformId();
        AppAiProviderSetting preferredSetting = preferredPlatform == null || !aiEnabled(appId)
                ? null : findEnabled(appId, preferredPlatform);
        String defaultModel = fallback == null ? null : modelFor(fallback);
        String selectedModel = preferred != null && preferredSetting != null ? preferred : defaultModel;
        AppAiProviderSetting selected = preferred != null && preferredSetting != null ? preferredSetting : fallback;
        return new AiModelSelection(defaultModel, idOf(fallback), preferred, preferredPlatform,
                selectedModel, idOf(selected), selected == null ? null : selected.getProviderCode());
    }

    @Transactional(readOnly = true)
    public AiModelSelection resolveForChat(Long userId, String appId, String providerCode,
                                           Long platformId, String requestedModel) {
        AppAiProviderSetting fallback = defaultSetting(appId);
        UserAppBinding binding = bindings.findByUserIdAndAppId(userId, appId).orElse(null);
        String preferred = binding == null ? null : binding.getPreferredAiModel();
        Long preferredPlatform = binding == null ? null : binding.getPreferredAiPlatformId();
        AppAiProviderSetting preferredSetting = preferredPlatform == null ? null : findEnabled(appId, preferredPlatform);
        Long routingId = platformId;
        if (routingId == null && blank(providerCode) && preferred != null && preferredSetting != null) {
            routingId = preferredPlatform;
        }
        AppAiProviderSetting selected = requireSetting(appId, providerCode, routingId);
        String defaultModel = fallback == null ? null : modelFor(fallback);
        String model = firstText(requestedModel, preferredSetting == null ? null : preferred,
                defaultModel, modelFor(selected));
        if (model == null) throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "请先为 APP 设置默认模型或在请求中指定模型");
        return new AiModelSelection(defaultModel, idOf(fallback), preferred, preferredPlatform,
                model, idOf(selected), selected.getProviderCode());
    }

    @Transactional
    public AiModelSelection savePreference(Long userId, String appId, String model, Long platformId) {
        UserAppBinding binding = bindings.findByUserIdAndAppId(userId, appId)
                .orElseThrow(() -> new BusinessException(ErrorCode.FORBIDDEN, "用户未绑定该 APP"));
        if (binding.getStatus() != BindingStatus.ENABLED)
            throw new BusinessException(ErrorCode.FORBIDDEN, "用户与 APP 的绑定关系已禁用");
        String normalized = trim(model);
        if (normalized == null) {
            binding.setPreferredAiModel(null, null);
            return describe(userId, appId);
        }
        if (normalized.length() > 191) throw new BusinessException(ErrorCode.BAD_REQUEST, "模型 ID 不能超过 191 个字符");
        AppAiProviderSetting selected = requireSetting(appId, null, platformId);
        boolean available = false;
        for (Map<String, Object> entry : catalog.list(appId, null, idOf(selected))) {
            if (normalized.equals(entry.get("id")) && chatModel(entry)) {
                available = true;
                break;
            }
        }
        if (!available) throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "所选平台没有该模型");
        binding.setPreferredAiModel(normalized, idOf(selected));
        return describe(userId, appId);
    }

    @Transactional(readOnly = true)
    public AppAiProviderSetting requireSetting(String appId, String providerCode, Long platformId) {
        AppPlatformPolicy policy = policies.find(appId, PlatformConfigCategory.AI).orElse(null);
        if (policy != null && !policy.isEnabled())
            throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "APP AI 策略已停用");
        List<AppAiProviderSetting> appSettings = settings.findByAppIdOrderByIdAsc(appId);
        if (platformId != null) {
            AppAiProviderSetting selected = findEnabled(appSettings, platformId);
            if (selected == null) throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "APP 未启用该 AI 平台配置");
            if (!blank(providerCode) && !providerCode.trim().equalsIgnoreCase(selected.getProviderCode()))
                throw new BusinessException(ErrorCode.BAD_REQUEST, "platformId 与 providerCode 不匹配");
            return selected;
        }
        if (blank(providerCode)) {
            AppAiProviderSetting selectedDefault = defaultSetting(appId);
            if (selectedDefault != null) return selectedDefault;
        }
        String code = firstText(providerCode, policy == null ? null : policy.getProviderCode());
        if (code != null) {
            AppAiProviderSetting first = null;
            for (AppAiProviderSetting setting : appSettings) {
                if (!setting.isEnabled() || !code.equalsIgnoreCase(setting.getProviderCode()) || !active(setting)) continue;
                if (setting.isDefaultProvider()) return setting;
                if (first == null) first = setting;
            }
            if (first != null) return first;
            throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "APP 未启用该 AI 平台");
        }
        AppAiProviderSetting selected = defaultSetting(appSettings);
        if (selected == null) throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "APP 未配置可用 AI 平台");
        return selected;
    }

    private AppAiProviderSetting defaultSetting(String appId) {
        AppPlatformPolicy policy = policies.find(appId, PlatformConfigCategory.AI).orElse(null);
        if (policy != null && !policy.isEnabled()) return null;
        List<AppAiProviderSetting> appSettings = settings.findByAppIdOrderByIdAsc(appId);
        AppAiProviderSetting selected = defaultSetting(appSettings);
        if (selected != null && selected.isDefaultProvider()) return selected;
        if (policy != null && !blank(policy.getProviderCode())) {
            for (AppAiProviderSetting setting : appSettings) {
                if (setting.isEnabled() && policy.getProviderCode().equalsIgnoreCase(setting.getProviderCode())
                        && active(setting)) return setting;
            }
        }
        return selected;
    }

    private boolean aiEnabled(String appId) {
        AppPlatformPolicy policy = policies.find(appId, PlatformConfigCategory.AI).orElse(null);
        return policy == null || policy.isEnabled();
    }

    private AppAiProviderSetting defaultSetting(List<AppAiProviderSetting> appSettings) {
        AppAiProviderSetting first = null;
        for (AppAiProviderSetting setting : appSettings) {
            if (!setting.isEnabled() || !active(setting)) continue;
            if (setting.isDefaultProvider()) return setting;
            if (first == null) first = setting;
        }
        return first;
    }

    private AppAiProviderSetting findEnabled(String appId, Long platformId) {
        return findEnabled(settings.findByAppIdOrderByIdAsc(appId), platformId);
    }

    private AppAiProviderSetting findEnabled(List<AppAiProviderSetting> appSettings, Long platformId) {
        for (AppAiProviderSetting setting : appSettings) {
            if (setting.isEnabled() && platformId.equals(setting.getAiProviderConfigId()) && active(setting)) return setting;
        }
        return null;
    }

    private boolean active(AppAiProviderSetting setting) {
        return platform(setting) != null;
    }

    public AiProviderConfig platform(AppAiProviderSetting setting) {
        AiProviderConfig platform = setting.getAiProviderConfigId() == null
                ? platforms.findFirstByProviderCodeOrderByIdAsc(setting.getProviderCode()).orElse(null)
                : platforms.findById(setting.getAiProviderConfigId()).orElse(null);
        return platform != null && platform.isEnabled() ? platform : null;
    }

    private String modelFor(AppAiProviderSetting setting) {
        String configured = trim(setting.getDefaultModel());
        if (configured != null) return configured;
        AiProviderConfig platform = platform(setting);
        if (platform == null) return null;
        try {
            JsonNode config = mapper.readTree(platform.getConfigJson() == null ? "{}" : platform.getConfigJson());
            return trim(config.path("defaultModel").asText(null));
        } catch (Exception ex) {
            return null;
        }
    }

    private Long idOf(AppAiProviderSetting setting) { return setting == null ? null : setting.getAiProviderConfigId(); }
    private boolean chatModel(Map<String, Object> entry) {
        String type = String.valueOf(entry.get("type"));
        return "chat".equalsIgnoreCase(type) || "text".equalsIgnoreCase(type);
    }
    private boolean blank(String value) { return value == null || value.trim().isEmpty(); }
    private String trim(String value) { return blank(value) ? null : value.trim(); }
    private String firstText(String... values) {
        for (String value : values) if (!blank(value)) return value.trim();
        return null;
    }
}

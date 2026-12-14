package com.lianpayhub.service.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.service.ai.AiModelSelection.DefaultModel;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.domain.ai.AppAiProviderSetting;
import com.lianpayhub.domain.platform.AppPlatformPolicy;
import com.lianpayhub.domain.platform.PlatformConfigCategory;
import com.lianpayhub.domain.user.BindingStatus;
import com.lianpayhub.domain.user.UserAppBinding;
import com.lianpayhub.repository.AiProviderConfigRepository;
import com.lianpayhub.repository.AppInfoRepository;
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
    private final AppInfoRepository apps;

    public AiModelSelectionService(AppAiProviderSettingRepository settings, AiProviderConfigRepository platforms,
                                   UserAppBindingRepository bindings, AppPlatformPolicyService policies,
                                   AiModelCatalogService catalog, ObjectMapper mapper, AppInfoRepository apps) {
        this.settings = settings;
        this.platforms = platforms;
        this.bindings = bindings;
        this.policies = policies;
        this.catalog = catalog;
        this.mapper = mapper;
        this.apps = apps;
    }

    @Transactional(readOnly = true)
    public Map<String, DefaultModel> typeDefaults(String appId) {
        return apps.findByAppId(appId).map(app -> {
            String json = app.getAiTypeDefaults();
            if (json == null) return java.util.Collections.<String, DefaultModel>emptyMap();
            try {
                Map<String, DefaultModel> defaults = new java.util.LinkedHashMap<>();
                java.util.Iterator<Map.Entry<String, JsonNode>> entries = mapper.readTree(json).fields();
                while (entries.hasNext()) {
                    Map.Entry<String, JsonNode> entry = entries.next();
                    JsonNode value = entry.getValue();
                    defaults.put(entry.getKey(), value.isIntegralNumber()
                            ? new DefaultModel(value.longValue(), null) : mapper.treeToValue(value, DefaultModel.class));
                }
                return defaults;
            } catch (java.io.IOException ex) {
                throw new BusinessException(ErrorCode.SERVER_ERROR, "APP AI 类型配置无法读取");
            }
        }).orElseGet(java.util.Collections::emptyMap);
    }

    @Transactional
    public Map<String, DefaultModel> saveTypeDefaults(String appId, Map<String, DefaultModel> requested) {
        com.lianpayhub.domain.app.AppInfo app = apps.findByAppId(appId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "APP 不存在"));
        Map<String, DefaultModel> defaults = new java.util.LinkedHashMap<>();
        requested.forEach((key, value) -> {
            String type = AiModelCatalogService.normalizeType(key);
            if (type.isEmpty() || value == null || value.getPlatformId() == null || defaults.containsKey(type))
                throw new BusinessException(ErrorCode.BAD_REQUEST, "默认平台配置无效");
            Long id = value.getPlatformId();
            requireSetting(appId, null, id);
            String model = trim(value.getModel());
            if (model != null && catalog.platformModels(id, type).stream().noneMatch(entry ->
                    model.equals(entry.get("id")) && entry.get("pricing") instanceof Map
                            && Boolean.TRUE.equals(((Map<?, ?>) entry.get("pricing")).get("available"))))
                throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "所选平台没有该类型的可计费模型");
            defaults.put(type, new DefaultModel(id, model));
        });
        try { app.setAiTypeDefaults(mapper.writeValueAsString(defaults)); }
        catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new BusinessException(ErrorCode.SERVER_ERROR, "APP AI 类型配置无法保存");
        }
        return defaults;
    }

    @Transactional(readOnly = true)
    public AppAiProviderSetting requireSettingForType(String appId, String providerCode, Long platformId, String type) {
        String normalized = AiModelCatalogService.normalizeType(type);
        if (platformId == null && blank(providerCode) && !normalized.isEmpty()) {
            Map<String, DefaultModel> defaults = typeDefaults(appId);
            DefaultModel configured = defaults.get(normalized);
            if (configured == null && ("speech".equals(normalized) || "music".equals(normalized)))
                configured = defaults.get("audio");
            if (configured != null) platformId = configured.getPlatformId();
        }
        return requireSetting(appId, providerCode, platformId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listPlatforms(String appId) {
        List<Map<String, Object>> result = new java.util.ArrayList<>();
        if (!aiEnabled(appId)) return result;
        Long defaultId = idOf(defaultSetting(appId));
        Map<String, DefaultModel> defaults = typeDefaults(appId);
        java.util.Set<Long> seen = new java.util.HashSet<>();
        for (AppAiProviderSetting setting : settings.findByAppIdOrderByIdAsc(appId)) {
            if (!setting.isEnabled() || !active(setting) || !seen.add(idOf(setting))) continue;
            AiProviderConfig platform = platform(setting);
            if (platform == null) continue;
            java.util.Set<String> types = new java.util.TreeSet<>();
            for (Map<String, Object> model : catalog.platformModels(platform.getId(), null)) {
                Object pricing = model.get("pricing");
                if (pricing instanceof Map && Boolean.TRUE.equals(((Map<?, ?>) pricing).get("available")))
                    types.add(String.valueOf(model.get("type")));
            }
            Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("platformId", platform.getId());
            row.put("providerCode", platform.getProviderCode());
            row.put("name", platform.getDisplayName());
            row.put("default", platform.getId().equals(defaultId));
            row.put("modelTypes", types);
            row.put("defaultForTypes", defaults.entrySet().stream()
                    .filter(entry -> platform.getId().equals(entry.getValue().getPlatformId()))
                    .map(Map.Entry::getKey).sorted().collect(java.util.stream.Collectors.toList()));
            row.put("supportsInvoke", "acedata".equals(platform.getProviderCode())
                    || ("moacode".equals(platform.getProviderCode()) && types.contains("image")));
            result.add(row);
        }
        return result;
    }

    /** Public model discovery follows the same APP platform routing as chat; no user login is needed. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listModels(String appId, String providerCode, Long platformId, String type) {
        try {
            AppAiProviderSetting setting = requireSettingForType(appId, providerCode, platformId, type);
            AiProviderConfig platform = platform(setting);
            if (platform == null) return java.util.Collections.emptyList();
            return catalog.platformModels(platform.getId(), type);
        } catch (BusinessException ex) {
            if (ex.errorCode() == ErrorCode.AI_MODEL_UNAVAILABLE) return java.util.Collections.emptyList();
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public AiModelSelection describe(Long userId, String appId) {
        AppAiProviderSetting fallback = chatDefault(appId);
        UserAppBinding binding = bindings.findByUserIdAndAppId(userId, appId).orElse(null);
        String preferred = binding == null ? null : binding.getPreferredAiModel();
        Long preferredPlatform = binding == null ? null : binding.getPreferredAiPlatformId();
        AppAiProviderSetting preferredSetting = preferredPlatform == null || !aiEnabled(appId)
                ? null : findEnabled(appId, preferredPlatform);
        Map<String, DefaultModel> defaults = accountDefaults(appId, fallback);
        String defaultModel = fallback == null ? null : defaults.get("chat").getModel();
        String selectedModel = preferred != null && preferredSetting != null ? preferred : defaultModel;
        AppAiProviderSetting selected = preferred != null && preferredSetting != null ? preferredSetting : fallback;
        return new AiModelSelection(defaults, preferred, preferredPlatform,
                selectedModel, idOf(selected), selected == null ? null : selected.getProviderCode());
    }

    @Transactional(readOnly = true)
    public AiModelSelection resolveForChat(Long userId, String appId, String providerCode,
                                           Long platformId, String requestedModel) {
        AppPlatformPolicy policy = policies.find(appId, PlatformConfigCategory.AI).orElse(null);
        requireEnabledPolicy(policy);
        DefaultModel chat = typeDefaults(appId).get("chat");
        List<AppAiProviderSetting> appSettings = settings.findByAppIdOrderByIdAsc(appId);
        UserAppBinding binding = bindings.findByUserIdAndAppId(userId, appId).orElse(null);
        String preferred = binding == null ? null : binding.getPreferredAiModel();
        Long preferredPlatform = binding == null ? null : binding.getPreferredAiPlatformId();
        Long targetPlatform = platformId == null && blank(providerCode) && chat != null ? chat.getPlatformId() : platformId;
        AppAiProviderSetting selected = requireSetting(policy, appSettings, providerCode, targetPlatform);
        Long selectedId = idOf(selected);
        String model = firstText(requestedModel,
                selectedId != null && selectedId.equals(preferredPlatform) ? preferred : null,
                chat != null && java.util.Objects.equals(chat.getPlatformId(), selectedId) ? chat.getModel() : null);
        if (model == null) model = modelFor(selected);
        if (model == null) {
            AppAiProviderSetting fallback = chat == null ? defaultSetting(policy, appSettings) : findEnabled(appSettings, chat.getPlatformId());
            if (fallback != null) model = firstText(chat == null ? null : chat.getModel(), modelFor(fallback));
        }
        if (model == null) throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "请先为 APP 设置默认模型或在请求中指定模型");
        return new AiModelSelection(java.util.Collections.emptyMap(), preferred, preferredPlatform,
                model, selectedId, selected.getProviderCode());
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
        AppAiProviderSetting selected = requireSettingForType(appId, null, platformId, "chat");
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
        requireEnabledPolicy(policy);
        return requireSetting(policy, settings.findByAppIdOrderByIdAsc(appId), providerCode, platformId);
    }

    private void requireEnabledPolicy(AppPlatformPolicy policy) {
        if (policy != null && !policy.isEnabled())
            throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "APP AI 策略已停用");
    }

    private AppAiProviderSetting requireSetting(AppPlatformPolicy policy, List<AppAiProviderSetting> appSettings,
                                                  String providerCode, Long platformId) {
        if (platformId != null) {
            AppAiProviderSetting selected = findEnabled(appSettings, platformId);
            if (selected == null) throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "APP 未启用该 AI 平台配置");
            if (!blank(providerCode) && !providerCode.trim().equalsIgnoreCase(selected.getProviderCode()))
                throw new BusinessException(ErrorCode.BAD_REQUEST, "platformId 与 providerCode 不匹配");
            return selected;
        }
        if (blank(providerCode)) {
            AppAiProviderSetting selectedDefault = defaultSetting(policy, appSettings);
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
        return defaultSetting(policy, settings.findByAppIdOrderByIdAsc(appId));
    }

    private AppAiProviderSetting defaultSetting(AppPlatformPolicy policy, List<AppAiProviderSetting> appSettings) {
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

    private AppAiProviderSetting chatDefault(String appId) {
        if (!aiEnabled(appId)) return null;
        DefaultModel configured = typeDefaults(appId).get("chat");
        return configured == null ? defaultSetting(appId) : findEnabled(appId, configured.getPlatformId());
    }

    private Map<String, DefaultModel> accountDefaults(String appId, AppAiProviderSetting chat) {
        Map<String, DefaultModel> result = new java.util.LinkedHashMap<>();
        if (!aiEnabled(appId)) return result;
        typeDefaults(appId).forEach((type, value) -> {
            if (findEnabled(appId, value.getPlatformId()) != null) result.put(type, value);
        });
        if (chat != null) {
            DefaultModel configured = result.get("chat");
            result.put("chat", new DefaultModel(idOf(chat),
                    firstText(configured == null ? null : configured.getModel(), modelFor(chat))));
        }
        return result;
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

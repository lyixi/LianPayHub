package com.lianpayhub.service.ai;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.AppAiProviderSetting;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.repository.AiProviderConfigRepository;
import com.lianpayhub.repository.AppAiProviderSettingRepository;
import com.lianpayhub.repository.AppInfoRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AppAiProviderSettingAdminService {
    private final AppAiProviderSettingRepository repository;
    private final AppInfoRepository appInfoRepository;
    private final AiProviderConfigRepository aiProviderConfigRepository;

    public AppAiProviderSettingAdminService(AppAiProviderSettingRepository repository,
                                            AppInfoRepository appInfoRepository,
                                            AiProviderConfigRepository aiProviderConfigRepository) {
        this.repository = repository;
        this.appInfoRepository = appInfoRepository;
        this.aiProviderConfigRepository = aiProviderConfigRepository;
    }

    @Transactional(readOnly = true)
    public List<AppAiProviderSetting> list(String appId) {
        return repository.findByAppIdOrderByIdAsc(appId);
    }

    @Transactional
    public AppAiProviderSetting upsert(String appId, Long platformId, String legacyProviderCode, boolean enabled,
                                       boolean autoProvisionUserKey, boolean defaultProvider, Long defaultQuotaUnits,
                                       Long dailyLimitUnits, String keyGroupId) {
        if (!appInfoRepository.existsByAppId(appId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "APP 不存在");
        }
        AiProviderConfig platform = platformId == null
                ? aiProviderConfigRepository.findFirstByProviderCodeOrderByIdAsc(legacyProviderCode)
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "AI 平台配置不存在"))
                : aiProviderConfigRepository.findById(platformId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "AI 平台配置不存在"));
        if (!enabled && defaultProvider) throw new BusinessException(ErrorCode.BAD_REQUEST, "停用的平台不能设为 APP 默认平台");
        if (defaultProvider) {
            for (AppAiProviderSetting setting : repository.findByAppIdOrderByIdAsc(appId)) {
                if (!platform.getId().equals(setting.getAiProviderConfigId()) && setting.isDefaultProvider()) {
                    setting.update(setting.getProviderCode(), setting.getAiProviderConfigId(), setting.isEnabled(),
                            setting.isAutoProvisionUserKey(), false, setting.getDefaultQuotaUnits(),
                            setting.getDailyLimitUnits(), setting.getKeyGroupId());
                }
            }
        }
        AppAiProviderSetting current = repository.findByAppIdAndAiProviderConfigId(appId, platform.getId()).orElse(null);
        if (current == null) {
            return repository.save(new AppAiProviderSetting(appId, platform.getProviderCode(), platform.getId(), enabled,
                    autoProvisionUserKey, defaultProvider, defaultQuotaUnits, dailyLimitUnits, keyGroupId));
        }
        current.update(platform.getProviderCode(), platform.getId(), enabled, autoProvisionUserKey, defaultProvider,
                defaultQuotaUnits, dailyLimitUnits, keyGroupId);
        return repository.save(current);
    }
}

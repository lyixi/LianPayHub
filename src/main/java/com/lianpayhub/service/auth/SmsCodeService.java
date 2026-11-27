package com.lianpayhub.service.auth;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.config.SecurityProperties;
import com.lianpayhub.domain.app.AppInfo;
import com.lianpayhub.domain.app.AppType;
import com.lianpayhub.domain.platform.AppPlatformPolicy;
import com.lianpayhub.domain.platform.PlatformConfigCategory;
import com.lianpayhub.service.app.AppService;
import com.lianpayhub.service.platform.AppPlatformPolicyService;
import com.fasterxml.jackson.databind.JsonNode;
import java.security.SecureRandom;
import java.time.Duration;
import org.springframework.stereotype.Service;

@Service
public class SmsCodeService {

    private final SecureRandom random = new SecureRandom();
    private final AppService appService;
    private final SecurityProperties securityProperties;
    private final SmsSender smsSender;
    private final AppPlatformPolicyService appPlatformPolicyService;
    private final SmsCodeStore codeStore;

    public SmsCodeService(AppService appService,
                          SecurityProperties securityProperties, SmsSender smsSender,
                          AppPlatformPolicyService appPlatformPolicyService, SmsCodeStore codeStore) {
        this.appService = appService;
        this.securityProperties = securityProperties;
        this.smsSender = smsSender;
        this.appPlatformPolicyService = appPlatformPolicyService;
        this.codeStore = codeStore;
    }

    public SendSmsCodeResult sendCode(String appId, String mobile, String ipAddress) {
        AppInfo appInfo = appService.requireEnabledApp(appId);
        requireMobileLoginSupported(appInfo);
        AppPlatformPolicy smsPolicy = requireEnabledPolicy(appId, PlatformConfigCategory.SMS, "APP 短信策略已停用");
        AppPlatformPolicy captchaPolicy = requireEnabledPolicy(appId, PlatformConfigCategory.CAPTCHA, "APP 验证码策略已停用");
        JsonNode smsPolicyJson = appPlatformPolicyService.policyJson(smsPolicy);
        JsonNode captchaPolicyJson = appPlatformPolicyService.policyJson(captchaPolicy);
        int cooldownSeconds = nonNegativeOrDefault(
                appPlatformPolicyService.intValue(smsPolicyJson, "cooldownSeconds",
                        securityProperties.getSmsCodeCooldownSeconds() == null ? 60 : securityProperties.getSmsCodeCooldownSeconds()),
                60);
        codeStore.requireWithinLimit("sms:mobile:" + appId + ":" + mobile, 5, Duration.ofMinutes(10));
        if (ipAddress != null && !ipAddress.trim().isEmpty()) {
            codeStore.requireWithinLimit("sms:ip:" + ipAddress.trim(), 30, Duration.ofMinutes(10));
        }

        int expireMinutes = positiveOrDefault(
                appPlatformPolicyService.intValue(captchaPolicyJson, "expireMinutes",
                        appPlatformPolicyService.intValue(smsPolicyJson, "expireMinutes",
                                securityProperties.getSmsCodeExpireMinutes() == null ? 5 : securityProperties.getSmsCodeExpireMinutes())),
                5);
        String code = generateCode();
        String nonce = codeStore.reserve(appId, mobile, code, expireMinutes, cooldownSeconds);
        try {
            smsSender.send(appId, mobile, code, expireMinutes);
        } catch (RuntimeException ex) {
            codeStore.removeIfCurrent(appId, mobile, nonce);
            throw ex;
        }
        return new SendSmsCodeResult(true, expireMinutes * 60,
                Boolean.TRUE.equals(securityProperties.getSmsDebugReturnCode()) ? code : null);
    }

    public void verifyAndConsume(String appId, String mobile, String code) {
        requireCode(code);
        codeStore.verifyAndConsume(appId, mobile, code, maxAttempts(appId));
    }

    public void verifyPairAndConsume(String appId, String oldMobile, String oldCode,
                                     String newMobile, String newCode) {
        requireCode(oldCode);
        requireCode(newCode);
        codeStore.verifyPairAndConsume(appId, oldMobile, oldCode, newMobile, newCode, maxAttempts(appId));
    }

    private int maxAttempts(String appId) {
        AppPlatformPolicy captchaPolicy = appPlatformPolicyService.find(appId, PlatformConfigCategory.CAPTCHA).orElse(null);
        JsonNode captchaPolicyJson = appPlatformPolicyService.policyJson(captchaPolicy);
        return positiveOrDefault(appPlatformPolicyService.intValue(captchaPolicyJson, "maxAttempts",
                securityProperties.getSmsCodeMaxAttempts() == null ? 5 : securityProperties.getSmsCodeMaxAttempts()), 5);
    }

    private void requireCode(String code) {
        if (isBlank(code)) throw new BusinessException(ErrorCode.BAD_REQUEST, "验证码不能为空");
    }

    private void requireMobileLoginSupported(AppInfo appInfo) {
        if (appInfo.getAppType() == AppType.DEVICE_ONLY || !appInfo.isNeedMobileLogin()) {
            throw new BusinessException(ErrorCode.CONFLICT, "当前 APP 不支持手机号登录");
        }
    }

    private String generateCode() {
        int value = random.nextInt(1000000);
        return String.format("%06d", value);
    }

    private int positiveOrDefault(Integer value, int defaultValue) {
        return value == null || value <= 0 ? defaultValue : value;
    }

    private int nonNegativeOrDefault(Integer value, int defaultValue) {
        return value == null || value < 0 ? defaultValue : value;
    }

    private AppPlatformPolicy requireEnabledPolicy(String appId, PlatformConfigCategory category, String disabledMessage) {
        AppPlatformPolicy policy = appPlatformPolicyService.find(appId, category).orElse(null);
        if (policy != null && !policy.isEnabled()) {
            throw new BusinessException(ErrorCode.CONFLICT, disabledMessage);
        }
        return policy;
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

}

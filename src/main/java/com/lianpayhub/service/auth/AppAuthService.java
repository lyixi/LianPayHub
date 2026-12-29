package com.lianpayhub.service.auth;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.config.SecurityProperties;
import com.lianpayhub.domain.app.AppInfo;
import com.lianpayhub.domain.app.AppType;
import com.lianpayhub.domain.log.AppLoginLog;
import com.lianpayhub.domain.log.AppLoginType;
import com.lianpayhub.domain.log.LogResultStatus;
import com.lianpayhub.domain.user.BindType;
import com.lianpayhub.domain.user.UserAppBinding;
import com.lianpayhub.domain.user.UserInfo;
import com.lianpayhub.repository.AppLoginLogRepository;
import com.lianpayhub.repository.UserAppBindingRepository;
import com.lianpayhub.repository.UserInfoRepository;
import com.lianpayhub.service.app.AppService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Optional;

@Service
public class AppAuthService {

    private final AppService appService;
    private final UserInfoRepository userInfoRepository;
    private final UserAppBindingRepository bindingRepository;
    private final AppLoginLogRepository loginLogRepository;
    private final SecurityProperties securityProperties;
    private final SmsCodeService smsCodeService;
    private final PasswordEncoder passwordEncoder;
    private final UserRefreshTokenService refreshTokenService;
    private final PasswordFailureRecorder passwordFailureRecorder;
    private final com.lianpayhub.service.ai.PointBenefitService pointBenefits;
    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entityManager;

    public AppAuthService(AppService appService, UserInfoRepository userInfoRepository,
                          UserAppBindingRepository bindingRepository, AppLoginLogRepository loginLogRepository,
                          SecurityProperties securityProperties,
                          SmsCodeService smsCodeService,
                          PasswordEncoder passwordEncoder,
                          UserRefreshTokenService refreshTokenService,
                          PasswordFailureRecorder passwordFailureRecorder,
                          com.lianpayhub.service.ai.PointBenefitService pointBenefits) {
        this.appService = appService;
        this.userInfoRepository = userInfoRepository;
        this.bindingRepository = bindingRepository;
        this.loginLogRepository = loginLogRepository;
        this.securityProperties = securityProperties;
        this.smsCodeService = smsCodeService;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokenService = refreshTokenService;
        this.passwordFailureRecorder = passwordFailureRecorder;
        this.pointBenefits = pointBenefits;
    }

    @Transactional
    public AppLoginResult loginByMobile(AppLoginCommand command) {
        Long userId = null;
        try {
            AppInfo appInfo = appService.requireEnabledApp(command.appId());
            if (appInfo.getAppType() == AppType.DEVICE_ONLY || !appInfo.isNeedMobileLogin()) {
                throw new BusinessException(ErrorCode.CONFLICT, "当前 APP 不支持手机号登录");
            }
            if (Boolean.TRUE.equals(securityProperties.getSmsCodeRequired())) {
                smsCodeService.verifyAndConsume(command.appId(), command.mobile(), command.code());
            }

            String scope = accountScope(appInfo);
            Optional<UserInfo> existing = findForApp(appInfo, command.mobile(), false);
            UserInfo userInfo = existing.orElseGet(() -> userInfoRepository.save(new UserInfo(command.mobile(), scope)));
            if (existing.isPresent()) {
                entityManager.refresh(userInfo, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
                if (!command.mobile().equals(userInfo.getMobile()))
                    throw new BusinessException(ErrorCode.CONFLICT, "账号资料已变化，请重新登录");
            }
            userId = userInfo.getId();
            requireLoginAvailable(userInfo);

            boolean firstAppLogin = !bindingRepository.existsByUserIdAndAppId(userInfo.getId(), command.appId());
            if (firstAppLogin) {
                bindingRepository.save(new UserAppBinding(userInfo.getId(), command.appId(), BindType.MOBILE_LOGIN));
            }
            pointBenefits.welcome(appInfo, userId, !existing.isPresent(), firstAppLogin);
            userInfo.markLogin();

            UserRefreshTokenService.IssuedTokens tokens = refreshTokenService.issue(
                    userInfo, appInfo, command.deviceCode(), command.ipAddress(), command.userAgent());
            loginLogRepository.save(new AppLoginLog(command.appId(), userInfo.getId(), userInfo.getMobile(),
                    AppLoginType.MOBILE, null, null, command.ipAddress(), command.userAgent(),
                    LogResultStatus.SUCCESS, null));
            userInfoRepository.save(userInfo);
            return loginResult(tokens, userInfo, command.appId());
        } catch (RuntimeException ex) {
            loginLogRepository.save(new AppLoginLog(command.appId(), userId, command.mobile(),
                    AppLoginType.MOBILE, null, null, command.ipAddress(), command.userAgent(),
                    LogResultStatus.FAILED, ex.getMessage()));
            throw ex;
        }
    }

    @Transactional
    public AppLoginResult loginByPassword(AppPasswordLoginCommand command) {
        Long userId = null;
        String mobile = null;
        try {
            AppInfo appInfo = appService.requireEnabledApp(command.appId());
            if (!appInfo.isAllowPasswordLogin()) {
                throw new BusinessException(ErrorCode.CONFLICT, "当前 APP 未开启密码登录");
            }

            String account = normalize(command.account());
            Optional<UserInfo> found = findForApp(appInfo, account, true);
            UserInfo userInfo = found
                    .orElseThrow(() -> new BusinessException(ErrorCode.BAD_REQUEST, "账号或密码错误"));
            userId = userInfo.getId();
            mobile = userInfo.getMobile();
            requireLoginAvailable(userInfo);
            String verifiedHash = userInfo.getPasswordHash();
            if (verifiedHash == null || !passwordEncoder.matches(command.password(), verifiedHash)) {
                passwordFailureRecorder.record(userInfo.getId(), userInfo.getTokenVersion());
                throw new BusinessException(ErrorCode.BAD_REQUEST, "账号或密码错误");
            }
            entityManager.refresh(userInfo, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
            requireLoginAvailable(userInfo);
            if (!verifiedHash.equals(userInfo.getPasswordHash()) || !(account.equals(userInfo.getMobile())
                    || account.equalsIgnoreCase(userInfo.getUsername()))) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "账号或密码错误");
            }

            if (!bindingRepository.existsByUserIdAndAppId(userInfo.getId(), command.appId())) {
                bindingRepository.save(new UserAppBinding(userInfo.getId(), command.appId(), BindType.MOBILE_LOGIN));
                pointBenefits.welcome(appInfo, userId, false, true);
            }
            userInfo.markLogin();
            userInfo.resetPasswordFailures();

            UserRefreshTokenService.IssuedTokens tokens = refreshTokenService.issue(
                    userInfo, appInfo, command.deviceCode(), command.ipAddress(), command.userAgent());
            loginLogRepository.save(new AppLoginLog(command.appId(), userInfo.getId(), userInfo.getMobile(),
                    AppLoginType.PASSWORD, null, null, command.ipAddress(), command.userAgent(),
                    LogResultStatus.SUCCESS, null));
            userInfoRepository.save(userInfo);
            return loginResult(tokens, userInfo, command.appId());
        } catch (RuntimeException ex) {
            loginLogRepository.save(new AppLoginLog(command.appId(), userId, mobile,
                    AppLoginType.PASSWORD, null, null, command.ipAddress(), command.userAgent(),
                    LogResultStatus.FAILED, ex.getMessage()));
            throw ex;
        }
    }

    @Transactional
    public void resetPassword(String appId, String mobile, String code, String newPassword) {
        AppInfo appInfo = appService.requireEnabledApp(appId);
        if (!appInfo.isNeedMobileLogin() || !appInfo.isAllowPasswordLogin()) {
            throw new BusinessException(ErrorCode.CONFLICT, "当前 APP 不支持密码找回");
        }
        smsCodeService.verifyAndConsume(appId, mobile, code);
        UserInfo userInfo = findForApp(appInfo, mobile, false)
                .orElseThrow(() -> new BusinessException(ErrorCode.BAD_REQUEST, "账号不存在或验证码无效"));
        entityManager.refresh(userInfo, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        if (!mobile.equals(userInfo.getMobile()) || !bindingRepository.existsByUserIdAndAppId(userInfo.getId(), appId)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "账号不存在或验证码无效");
        }
        if (userInfo.isLoginBlocked()) {
            throw new BusinessException(ErrorCode.CONFLICT, "用户已被禁用或已锁定");
        }
        if (newPassword == null || newPassword.length() < 8 || newPassword.length() > 64) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "密码长度需为 8-64 位");
        }
        userInfo.setPasswordHash(passwordEncoder.encode(newPassword));
        userInfo.resetPasswordFailures();
        userInfoRepository.save(userInfo);
        refreshTokenService.revokeByUser(userInfo.getId(), "password_reset");
    }

    @Transactional
    public AppLoginResult refresh(String refreshToken) {
        UserRefreshTokenService.IssuedTokens tokens = refreshTokenService.refresh(refreshToken);
        UserInfo userInfo = userInfoRepository.findById(tokens.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.FORBIDDEN, "用户不存在"));
        return loginResult(tokens, userInfo, tokens.getAppId());
    }

    @Transactional
    public void logout(String refreshToken) {
        refreshTokenService.revokeByToken(refreshToken, "logout");
    }

    @Transactional
    public void logoutAll(Long userId) {
        UserInfo userInfo = userInfoRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "用户不存在"));
        userInfo.bumpTokenVersion();
        userInfoRepository.save(userInfo);
        refreshTokenService.revokeByUser(userId, "logout_all");
    }

    @Transactional
    public void logoutDevice(Long userId, String appId, String deviceCode) {
        refreshTokenService.revokeByUserAndDevice(userId, appId, deviceCode, "logout_device");
    }

    private AppLoginResult loginResult(UserRefreshTokenService.IssuedTokens tokens, UserInfo userInfo, String appId) {
        return new AppLoginResult(
                tokens.getAccessToken(),
                tokens.getRefreshToken(),
                userInfo.getId(),
                userInfo.getMobile(),
                appId,
                userInfo.isMustChangePassword(),
                tokens.getAccessTokenExpiresInMinutes(),
                tokens.getRefreshTokenExpiresInMinutes()
        );
    }

    private String normalize(String value) {
        return value == null ? null : value.trim();
    }

    private void requireLoginAvailable(UserInfo user) {
        if (user.isLoginBlocked()) throw new BusinessException(ErrorCode.CONFLICT, "当前账号已被封禁或注销");
        if (user.isTemporarilyLocked()) {
            throw new BusinessException(ErrorCode.CONFLICT, "登录暂时冻结，请在 " + user.getLockedUntil() + " 后重试");
        }
    }

    private String accountScope(AppInfo appInfo) {
        return appInfo.isSingleAppAccount() ? UserInfo.appScope(appInfo.getAppId()) : UserInfo.GLOBAL_SCOPE;
    }

    private Optional<UserInfo> findForApp(AppInfo appInfo, String account, boolean usernameAllowed) {
        String scope = accountScope(appInfo);
        Optional<UserInfo> found = usernameAllowed
                ? userInfoRepository.findByAccountScopeAndUsername(scope, account)
                : Optional.empty();
        if (!found.isPresent()) found = userInfoRepository.findByAccountScopeAndMobile(scope, account);
        if (found.isPresent()) return found;
        if (!appInfo.isSingleAppAccount()) {
            return userInfoRepository.findByAccountScopeAndMobile("", account);
        }
        Optional<UserInfo> legacyGlobal = usernameAllowed
                ? userInfoRepository.findByAccountScopeAndUsername(UserInfo.GLOBAL_SCOPE, account)
                : Optional.empty();
        if (!legacyGlobal.isPresent()) legacyGlobal = userInfoRepository.findByAccountScopeAndMobile(UserInfo.GLOBAL_SCOPE, account);
        return legacyGlobal.filter(user -> bindingRepository.existsByUserIdAndAppId(user.getId(), appInfo.getAppId()));
    }
}

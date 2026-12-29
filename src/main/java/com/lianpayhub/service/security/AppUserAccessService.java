package com.lianpayhub.service.security;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.config.SecurityProperties;
import com.lianpayhub.domain.app.AppInfo;
import com.lianpayhub.domain.app.AppType;
import com.lianpayhub.domain.device.DeviceBindStatus;
import com.lianpayhub.domain.device.DeviceInfo;
import com.lianpayhub.domain.payment.PaymentOrder;
import com.lianpayhub.repository.DeviceInfoRepository;
import com.lianpayhub.domain.user.BindingStatus;
import com.lianpayhub.domain.user.UserAppBinding;
import com.lianpayhub.domain.user.UserInfo;
import com.lianpayhub.repository.UserAppBindingRepository;
import com.lianpayhub.repository.UserInfoRepository;
import com.lianpayhub.security.AppUserPrincipal;
import com.lianpayhub.service.app.AppService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AppUserAccessService {

    private final SecurityProperties securityProperties;
    private final AppService appService;
    private final DeviceInfoRepository devices;
    private final UserInfoRepository userInfoRepository;
    private final UserAppBindingRepository bindingRepository;

    public AppUserAccessService(SecurityProperties securityProperties,
                                AppService appService,
                                UserInfoRepository userInfoRepository,
                                UserAppBindingRepository bindingRepository, DeviceInfoRepository devices) {
        this.devices = devices;
        this.securityProperties = securityProperties;
        this.appService = appService;
        this.userInfoRepository = userInfoRepository;
        this.bindingRepository = bindingRepository;
    }

    @Transactional(readOnly = true)
    public void requireOrderAccess(PaymentOrder order, String authenticatedApp, AppUserPrincipal principal,
                                   String deviceCode) {
        if (authenticatedApp != null && !authenticatedApp.equals(order.getAppId())) {
            throw missingOrder();
        }
        if (order.getUserId() != null) {
            if (principal == null || !order.getAppId().equals(principal.getAppId())
                    || !order.getUserId().equals(principal.getUserId())) {
                throw missingOrder();
            }
            return;
        }
        if (authenticatedApp == null || order.getDeviceId() == null || deviceCode == null
                || appService.requireEnabledApp(authenticatedApp).getAppType() != AppType.DEVICE_ONLY
                || !devices.findById(order.getDeviceId())
                        .filter(device -> authenticatedApp.equals(device.getAppId()))
                        .filter(device -> device.getBindStatus() != DeviceBindStatus.BLACKLISTED)
                        .filter(device -> deviceCode.equals(device.getDeviceCode())).isPresent()) {
            throw missingOrder();
        }
    }

    private BusinessException missingOrder() {
        return new BusinessException(ErrorCode.NOT_FOUND, "订单不存在");
    }

    @Transactional(readOnly = true)
    public void requireDeviceAccess(String appId, Long deviceId, AppUserPrincipal principal) {
        DeviceInfo device = devices.findById(deviceId)
                .filter(item -> appId.equals(item.getAppId()))
                .filter(item -> item.getBindStatus() != DeviceBindStatus.BLACKLISTED)
                .orElseThrow(() -> new BusinessException(ErrorCode.FORBIDDEN, "设备不可用"));
        if (Boolean.TRUE.equals(securityProperties.getApiAuthEnabled())
                && appService.requireEnabledApp(appId).getAppType() != AppType.DEVICE_ONLY
                && (principal == null || !appId.equals(principal.getAppId())
                || !principal.getUserId().equals(device.getUserId()))) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "无权访问该设备");
        }
    }

    @Transactional(readOnly = true)
    public void requireUserAccessWhenNeeded(String appId, Long userId, AppUserPrincipal principal) {
        AppInfo appInfo = appService.requireEnabledApp(appId);
        if (appInfo.getAppType() == AppType.DEVICE_ONLY) {
            if (userId != null) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "纯设备应用不支持用户身份");
            }
            return;
        }
        if (!Boolean.TRUE.equals(securityProperties.getApiAuthEnabled())) {
            return;
        }
        if (userId == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "标准 APP 接口必须提供 userId");
        }
        if (principal == null) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "请先登录");
        }
        if (!appId.equals(principal.getAppId()) || !userId.equals(principal.getUserId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "登录用户与请求用户不匹配");
        }

        UserInfo userInfo = userInfoRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "用户不存在"));
        if (!userInfo.isEnabled()) {
            throw new BusinessException(ErrorCode.CONFLICT, "用户已被禁用");
        }
        UserAppBinding binding = bindingRepository.findByUserIdAndAppId(userId, appId)
                .orElseThrow(() -> new BusinessException(ErrorCode.FORBIDDEN, "用户未绑定该 APP"));
        if (binding.getStatus() != BindingStatus.ENABLED) {
            throw new BusinessException(ErrorCode.CONFLICT, "用户与 APP 的绑定关系已禁用");
        }
    }
}

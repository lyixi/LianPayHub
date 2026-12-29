package com.lianpayhub.web.api;

import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.domain.device.DeviceInfo;
import com.lianpayhub.security.AppUserPrincipal;
import com.lianpayhub.service.security.AppUserAccessService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.lianpayhub.service.device.DeviceService;
import com.lianpayhub.service.device.RecordLaunchCommand;
import com.lianpayhub.service.device.RegisterDeviceCommand;
import com.lianpayhub.service.rate.RateLimitService;
import jakarta.validation.Valid;
import java.time.Duration;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/device")
public class DeviceController {

    private final DeviceService deviceService;
    private final RateLimitService rateLimitService;

    private final AppUserAccessService access;

    public DeviceController(DeviceService deviceService, RateLimitService rateLimitService, AppUserAccessService access) {
        this.access = access;
        this.deviceService = deviceService;
        this.rateLimitService = rateLimitService;
    }

    @PostMapping("/register")
    public ApiResponse<Registration> register(@Valid @RequestBody RegisterDeviceRequest request) {
        rateLimitService.requireWithinLimit("device:register:" + request.appId() + ":" + request.deviceCode(),
                30, Duration.ofMinutes(1));
        DeviceInfo device = deviceService.registerOrGet(new RegisterDeviceCommand(
                request.appId(),
                request.deviceCode(),
                request.deviceName(),
                request.deviceType(),
                request.deviceFingerprint()
        ));
        return ApiResponse.ok(new Registration(device));
    }

    public static final class Registration {
        public final Long id;
        public final String appId;
        public final String deviceCode;

        Registration(DeviceInfo device) {
            id = device.getId();
            appId = device.getAppId();
            deviceCode = device.getDeviceCode();
        }
    }

    @PostMapping("/launch")
    public ApiResponse<Void> launch(@Valid @RequestBody LaunchRequest request,
                                    @AuthenticationPrincipal AppUserPrincipal principal) {
        if (request.userId() != null) {
            access.requireUserAccessWhenNeeded(request.appId(), request.userId(), principal);
        }
        rateLimitService.requireWithinLimit("device:launch:" + request.appId() + ":" + request.deviceCode(),
                120, Duration.ofMinutes(1));
        deviceService.recordLaunch(new RecordLaunchCommand(
                request.appId(),
                request.deviceCode(),
                request.userId(),
                request.platform(),
                request.branch(),
                request.channel(),
                request.platformEnvironment(),
                request.versionName(),
                request.versionCode(),
                request.version(),
                request.networkType(),
                request.ipAddress(),
                request.sessionId(),
                request.previousSessionId(),
                request.previousSessionStartAt(),
                request.previousSessionEndAt(),
                request.previousDurationSeconds(),
                request.eventData()
        ));
        return ApiResponse.ok();
    }
}

package com.lianpayhub.web.admin;

import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.domain.app.AppInfo;
import com.lianpayhub.service.app.AppService;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import javax.validation.Valid;
import javax.validation.constraints.Min;
import javax.validation.constraints.Max;

@RestController
@RequestMapping("/admin/account-purchase")
public class AdminAccountPurchaseController {
    private final AppService apps;

    public AdminAccountPurchaseController(AppService apps) { this.apps = apps; }

    @GetMapping
    public ApiResponse<Options> get(@RequestParam String appId) {
        return ApiResponse.ok(new Options(apps.requireEnabledApp(appId)));
    }

    @PutMapping
    @Transactional
    public ApiResponse<Options> update(@RequestParam String appId, @Valid @RequestBody Options options) {
        AppInfo app = apps.requireEnabledApp(appId);
        options.applyTo(app);
        return ApiResponse.ok(new Options(app));
    }

    public static class Options {
        public boolean vip;
        public boolean points;
        @Min(1) @Max(3650) public Integer pointValidityDays;
        public Boolean independentPointWallet;
        public Boolean sharedMembership;
        public Options() {}
        void applyTo(AppInfo app) {
            app.setPurchaseOptions(vip, points);
            if (pointValidityDays != null) app.setPointValidityDays(pointValidityDays);
            if (independentPointWallet != null) app.setIndependentPointWallet(independentPointWallet);
            if (sharedMembership != null) app.setSharedMembership(sharedMembership);
        }
        Options(AppInfo app) {
            vip = app.isVipPurchaseEnabled();
            points = app.isPointsPurchaseEnabled();
            pointValidityDays = app.getPointValidityDays();
            independentPointWallet = app.isIndependentPointWallet();
            sharedMembership = app.isSharedMembership();
        }
    }
}

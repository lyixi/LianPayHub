package com.lianpayhub.web.admin;

import com.lianpayhub.security.AdminAccess;
import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.domain.app.AppInfo;
import com.lianpayhub.service.app.AppService;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;

@RestController
@RequestMapping("/admin/api/account-purchase")
public class AdminAccountPurchaseController {
    private final AppService apps;

    public AdminAccountPurchaseController(AppService apps) { this.apps = apps; }

    @AdminAccess("commerce.read")
    @GetMapping
    public ApiResponse<Options> get(@RequestParam String appId) {
        return ApiResponse.ok(new Options(apps.requireEnabledApp(appId)));
    }

    @AdminAccess("commerce.update")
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
        @Valid public com.lianpayhub.domain.ai.PointBenefits pointBenefits;
        @Size(max = 1000) public String manualPaymentInstructions;
        @Size(max = 512) @Pattern(regexp = "^(?:https://[^\\s]+)?$", message = "商城客服链接必须使用 HTTPS")
        public String supportUrl;
        public Options() {}
        public Integer getPointValidityDays() { return pointValidityDays; }
        public com.lianpayhub.domain.ai.PointBenefits getPointBenefits() { return pointBenefits; }
        public String getManualPaymentInstructions() { return manualPaymentInstructions; }
        public String getSupportUrl() { return supportUrl; }
        void applyTo(AppInfo app) {
            app.setPurchaseOptions(vip, points);
            if (pointValidityDays != null) app.setPointValidityDays(pointValidityDays);
            if (independentPointWallet != null) app.setIndependentPointWallet(independentPointWallet);
            if (sharedMembership != null) app.setSharedMembership(sharedMembership);
            if (pointBenefits != null) {
                if (pointBenefits.terms == null && app.getPointBenefits() != null)
                    pointBenefits.terms = app.getPointBenefits().terms;
                app.setPointBenefits(pointBenefits);
            }
            if (manualPaymentInstructions != null) app.setManualPaymentInstructions(manualPaymentInstructions);
            if (supportUrl != null) app.setPurchaseSupportUrl(supportUrl);
        }
        Options(AppInfo app) {
            vip = app.isVipPurchaseEnabled();
            points = app.isPointsPurchaseEnabled();
            pointValidityDays = app.getPointValidityDays();
            independentPointWallet = app.isIndependentPointWallet();
            sharedMembership = app.isSharedMembership();
            pointBenefits = app.getPointBenefits();
            manualPaymentInstructions = app.getManualPaymentInstructions();
            supportUrl = app.getPurchaseSupportUrl();
        }
    }
}

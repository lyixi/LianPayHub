package com.lianpayhub.web.admin;

import com.lianpayhub.security.AdminAccess;
import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.domain.app.AppInfo;
import com.lianpayhub.repository.AppInfoRepository;
import com.lianpayhub.service.app.AppService;
import com.lianpayhub.service.app.ChangeAppStatusCommand;
import com.lianpayhub.service.app.CreateAppCommand;
import com.lianpayhub.service.app.CreateAppResult;
import com.lianpayhub.service.app.ResetAppSecretResult;
import com.lianpayhub.service.app.UpdateAppCommand;
import com.lianpayhub.service.admin.AdminAggregateService;
import com.lianpayhub.service.admin.IntegrationPackageService;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/api/apps")
public class AdminAppController {

    private final AppService appService;
    private final AppInfoRepository appInfoRepository;
    private final AdminAggregateService adminAggregateService;
    private final IntegrationPackageService integrationPackageService;
    private final com.lianpayhub.service.app.AppAccountScopeService appAccountScopeService;

    public AdminAppController(AppService appService, AppInfoRepository appInfoRepository,
                              AdminAggregateService adminAggregateService,
                              IntegrationPackageService integrationPackageService,
                              com.lianpayhub.service.app.AppAccountScopeService appAccountScopeService) {
        this.appService = appService;
        this.appInfoRepository = appInfoRepository;
        this.adminAggregateService = adminAggregateService;
        this.integrationPackageService = integrationPackageService;
        this.appAccountScopeService = appAccountScopeService;
    }

    @AdminAccess("apps.create")
    @PostMapping
    @Transactional
    public ApiResponse<CreateAppResult> create(@Valid @RequestBody CreateAppRequest request) {
        CreateAppResult created = appService.createApp(new CreateAppCommand(
                request.appId(),
                request.appName(),
                request.appType(),
                request.needMobileLogin(),
                request.needDeviceVip(),
                request.allowPasswordLogin(),
                request.singleAppAccount(),
                request.allowAvatarUpload(),
                request.accessTokenMinutes(),
                request.refreshTokenMinutes(),
                request.enableUserAiKey(),
                request.defaultAiQuotaUnits(),
                request.defaultAiProviderCode()
        ));
        if (request.getPurchase() != null) {
            request.getPurchase().applyTo(appInfoRepository.findById(created.getId()).orElseThrow());
        }
        return ApiResponse.ok(created);
    }

    @AdminAccess("apps.read")
    @GetMapping
    public ApiResponse<List<AppInfo>> list() {
        return ApiResponse.ok(appInfoRepository.findAll());
    }

    @AdminAccess({"apps.read", "devices.read", "members.read", "commerce.read", "users.read", "logs.read", "launches.read", "bindings.read"})
    @GetMapping("/{id}/aggregate")
    public ApiResponse<AppAggregateResult> aggregate(@PathVariable Long id) {
        return ApiResponse.ok(adminAggregateService.appAggregate(id));
    }

    @AdminAccess("apps.read")
    @GetMapping("/{id}/integration-package")
    public ResponseEntity<String> integrationPackage(@PathVariable Long id) {
        String markdown = integrationPackageService.buildMarkdown(id);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename("lianpayhub-integration-" + id + ".md", StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(new MediaType("text", "markdown", StandardCharsets.UTF_8))
                .body(markdown);
    }

    @AdminAccess("apps.update")
    @PutMapping("/{id}")
    @Transactional
    public ApiResponse<AppInfo> update(@PathVariable Long id, @Valid @RequestBody UpdateAppRequest request) {
        if (Boolean.FALSE.equals(request.singleAppAccount()) && request.accountMergeChoices() != null) {
            appAccountScopeService.mergeAndDisable(id, request.accountMergeChoices());
        }
        AppInfo updated = appService.updateApp(id, new UpdateAppCommand(
                request.appName(),
                request.needMobileLogin(),
                request.needDeviceVip(),
                request.allowPasswordLogin(),
                request.singleAppAccount(),
                request.allowAvatarUpload(),
                request.accessTokenMinutes(),
                request.refreshTokenMinutes(),
                request.enableUserAiKey(),
                request.defaultAiQuotaUnits(),
                request.defaultAiProviderCode()
        ));
        if (request.getPurchase() != null) request.getPurchase().applyTo(updated);
        return ApiResponse.ok(updated);
    }

    @AdminAccess("apps.read")
    @GetMapping("/{id}/account-scope/preview")
    public ApiResponse<java.util.Map<String, Object>> accountScopePreview(@PathVariable Long id) {
        return ApiResponse.ok(appAccountScopeService.preview(id));
    }

    @AdminAccess("apps.update")
    @PostMapping("/{id}/account-scope/merge")
    public ApiResponse<java.util.Map<String, Object>> mergeAndDisableSingleAccounts(
            @PathVariable Long id, @RequestBody java.util.List<com.lianpayhub.service.app.AppAccountScopeService.MergeChoice> choices) {
        return ApiResponse.ok(appAccountScopeService.mergeAndDisable(id, choices));
    }

    @AdminAccess("apps.update")
    @PatchMapping("/{id}/status")
    public ApiResponse<AppInfo> changeStatus(@PathVariable Long id, @Valid @RequestBody ChangeAppStatusRequest request) {
        return ApiResponse.ok(appService.changeStatus(id, new ChangeAppStatusCommand(request.status())));
    }

    @AdminAccess("apps.delete")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        appService.deleteApp(id);
        return ApiResponse.ok();
    }

    @AdminAccess("apps.update")
    @PostMapping("/{id}/reset-secret")
    public ApiResponse<ResetAppSecretResult> resetSecret(@PathVariable Long id) {
        return ApiResponse.ok(appService.resetSecret(id));
    }
}

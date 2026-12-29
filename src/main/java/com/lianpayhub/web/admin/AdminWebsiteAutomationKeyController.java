package com.lianpayhub.web.admin;

import com.lianpayhub.security.AdminAccess;
import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.domain.website.WebsiteProduct;
import com.lianpayhub.service.website.WebsiteContentService;
import com.lianpayhub.service.website.WebsiteAutomationKeyService;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/api/website/automation-keys")
public class AdminWebsiteAutomationKeyController {
    private final WebsiteAutomationKeyService keys;
    private final WebsiteContentService website;
    public AdminWebsiteAutomationKeyController(WebsiteAutomationKeyService keys, WebsiteContentService website) { this.keys = keys; this.website = website; }

    @AdminAccess("automation.read")
    @GetMapping public ApiResponse<List<Map<String, Object>>> list() { return ApiResponse.ok(keys.list()); }
    @AdminAccess("automation.read")
    @GetMapping("/permissions") public ApiResponse<List<String>> permissions() { return ApiResponse.ok(WebsiteAutomationKeyService.PERMISSIONS); }
    @AdminAccess({"automation.read", "products.read"})
    @GetMapping("/products") public ApiResponse<List<Map<String, Object>>> products() {
        List<Map<String, Object>> result = new java.util.ArrayList<Map<String, Object>>();
        for (WebsiteProduct item : website.adminProducts()) {
            Map<String, Object> row = new java.util.LinkedHashMap<String, Object>(); row.put("slug", item.getSlug()); row.put("name", item.getName()); row.put("status", item.getStatus()); result.add(row);
        }
        return ApiResponse.ok(result);
    }
    @AdminAccess(value = "automation.create", fullWebsite = true)
    @PostMapping public ApiResponse<Map<String, Object>> create(@Valid @RequestBody CreateKeyRequest request) {
        if (request.productSlugs != null && !request.productSlugs.isEmpty()) {
            java.util.Set<String> existing = new java.util.HashSet<String>();
            for (WebsiteProduct item : website.adminProducts()) existing.add(item.getSlug());
            if (!existing.containsAll(request.productSlugs)) throw new com.lianpayhub.common.error.BusinessException(com.lianpayhub.common.error.ErrorCode.BAD_REQUEST, "产品范围包含不存在的产品");
        }
        return ApiResponse.ok(keys.create(request.name, request.permissions, request.productSlugs, request.expiresAt));
    }
    @AdminAccess(value = "automation.update", fullWebsite = true)
    @PatchMapping("/{id}/status") public ApiResponse<Void> status(@PathVariable long id, @RequestBody KeyStatusRequest request) { if (request == null || request.enabled == null) throw new com.lianpayhub.common.error.BusinessException(com.lianpayhub.common.error.ErrorCode.BAD_REQUEST, "enabled 必须是布尔值"); keys.setEnabled(id, request.enabled); return ApiResponse.ok(null); }
    @AdminAccess("automation.delete")
    @DeleteMapping("/{id}") public ApiResponse<Void> delete(@PathVariable long id) { keys.deleteDisabled(id); return ApiResponse.ok(null); }
    @AdminAccess("automation.read")
    @GetMapping("/calls") public ApiResponse<List<Map<String, Object>>> calls(@RequestParam(required = false) Long keyId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String runId, @RequestParam(defaultValue = "false") boolean failuresOnly) {
        return ApiResponse.ok(keys.calls(keyId, page, size,runId,failuresOnly));
    }
    public static class CreateKeyRequest {
        @NotBlank public String name;
        @NotEmpty public Collection<String> permissions;
        public Collection<String> productSlugs;
        public LocalDateTime expiresAt;
    }
    public static class KeyStatusRequest { public Boolean enabled; }
}

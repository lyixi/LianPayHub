package com.lianpayhub.web.admin;

import com.lianpayhub.security.AdminAccess;
import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.domain.website.WebsiteRedirect;
import com.lianpayhub.service.website.WebsiteRedirectService;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/api/website/redirects")
public class AdminWebsiteRedirectController {
    private final WebsiteRedirectService redirects;

    public AdminWebsiteRedirectController(WebsiteRedirectService redirects) {
        this.redirects = redirects;
    }

    @AdminAccess("redirects.read")
    @GetMapping
    public ApiResponse<List<WebsiteRedirect>> list() {
        return ApiResponse.ok(redirects.list());
    }

    @AdminAccess("redirects.create")
    @PostMapping
    public ApiResponse<WebsiteRedirect> create(@Valid @RequestBody RedirectRequest request) {
        return save(null, request);
    }

    @AdminAccess("redirects.update")
    @PutMapping("/{id}")
    public ApiResponse<WebsiteRedirect> update(@PathVariable Long id, @Valid @RequestBody RedirectRequest request) {
        return save(id, request);
    }

    @AdminAccess("redirects.delete")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        redirects.delete(id);
        return ApiResponse.ok();
    }

    private ApiResponse<WebsiteRedirect> save(Long id, RedirectRequest request) {
        return ApiResponse.ok(redirects.save(id, request.sourceUrl, request.targetUrl, request.statusCode, request.enabled));
    }

    public static class RedirectRequest {
        @NotBlank @Size(max = 2048) public String sourceUrl;
        @NotBlank @Size(max = 2048) public String targetUrl;
        public Integer statusCode;
        public Boolean enabled;
    }
}

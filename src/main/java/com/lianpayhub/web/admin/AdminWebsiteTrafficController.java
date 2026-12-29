package com.lianpayhub.web.admin;

import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.security.AdminAccess;
import com.lianpayhub.service.website.WebsiteTrafficService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/api/website")
public class AdminWebsiteTrafficController {
    private final WebsiteTrafficService traffic;

    public AdminWebsiteTrafficController(WebsiteTrafficService traffic) {
        this.traffic = traffic;
    }

    @AdminAccess({"products.read","articles.read","pages.read"})
    @GetMapping("/traffic")
    public ApiResponse<WebsiteTrafficService.Report> traffic(@RequestParam WebsiteTrafficService.Period period) {
        return ApiResponse.ok(traffic.report(period));
    }
}

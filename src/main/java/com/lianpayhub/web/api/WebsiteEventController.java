package com.lianpayhub.web.api;

import com.lianpayhub.domain.website.*;
import com.lianpayhub.security.ClientIpResolver;
import com.lianpayhub.service.website.WebsiteCounterService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
public class WebsiteEventController {
    private static final Pattern BOT = Pattern.compile("bot|spider|crawler|headless|curl/|wget/|python-requests|preview", Pattern.CASE_INSENSITIVE);
    private final WebsiteCounterService counters;
    private final ClientIpResolver ips;
    private final JdbcTemplate jdbc;

    public WebsiteEventController(WebsiteCounterService counters, ClientIpResolver ips, JdbcTemplate jdbc) {
        this.counters = counters;
        this.ips = ips;
        this.jdbc = jdbc;
    }

    public enum Kind { PRODUCT, ARTICLE, PAGE, ACTION }
    public record Event(@NotNull Kind kind, @Positive long id, UUID actionId, @NotNull UUID visitor) {}

    @PostMapping(value="/api/site/v1/events", consumes="application/json")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void recordEvent(@Valid @RequestBody Event event, HttpServletRequest request) {
        String agent = request.getHeader("User-Agent");
        if (agent == null || agent.isBlank() || BOT.matcher(agent).find()
                || "cross-site".equals(request.getHeader("Sec-Fetch-Site"))
                || (event.kind() == Kind.ACTION) != (event.actionId() != null)) return;
        if (!published(event)) return;
        String key = event.kind() + ":" + event.id();
        if (event.actionId() != null) key += ":" + event.actionId();
        counters.count(key, event.visitor().toString(), ips.resolve(request));
    }

    private boolean published(Event event) {
        if (event.kind() == Kind.ACTION) {
            return jdbc.query("""
                    SELECT actions_json, download_json, download_url, purchase_url
                    FROM website_product WHERE id=? AND status='PUBLISHED'
                    """, rs -> rs.next() && ProductActions.read(rs.getString(1), rs.getString(2),
                    rs.getString(3), rs.getString(4)).stream().anyMatch(a ->
                    event.actionId().toString().equals(a.actionId) && ProductActions.safeUrl(a.url)), event.id());
        }
        String table = switch (event.kind()) {
            case PRODUCT -> "website_product";
            case ARTICLE -> "website_article";
            case PAGE -> "website_page";
            case ACTION -> throw new IllegalStateException();
        };
        return jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM " + table + " WHERE id=? AND status='PUBLISHED')",
                Boolean.class, event.id());
    }
}

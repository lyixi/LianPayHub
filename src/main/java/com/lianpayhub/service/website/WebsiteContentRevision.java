package com.lianpayhub.service.website;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class WebsiteContentRevision {
    private final JdbcTemplate jdbc;
    private final boolean migrated;

    public WebsiteContentRevision(JdbcTemplate jdbc, @Value("${spring.flyway.enabled:false}") boolean migrated) {
        this.jdbc = jdbc;
        this.migrated = migrated;
    }

    public Long current() {
        return migrated ? jdbc.queryForObject(
                "SELECT content_revision FROM website_mcp_write_lock WHERE id=1", Long.class) : null;
    }

    /** Acquire the existing content writer lock and advance the visible revision on commit. */
    public boolean beginChange() {
        return migrated && jdbc.update("UPDATE website_mcp_write_lock SET content_revision=content_revision+1 WHERE id=1") == 1;
    }
}

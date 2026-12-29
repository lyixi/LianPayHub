package com.lianpayhub.domain.website;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.lianpayhub.domain.BaseEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "website_redirect", uniqueConstraints = @UniqueConstraint(name = "uk_website_redirect_source", columnNames = "source_key"))
public class WebsiteRedirect extends BaseEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @Column(name = "source_key", nullable = false, length = 64)
    private String sourceKey;

    @Column(name = "source_url", nullable = false, length = 2048)
    private String sourceUrl;

    @Column(name = "target_url", nullable = false, length = 2048)
    private String targetUrl;

    @Column(name = "status_code", nullable = false)
    private int statusCode;

    @Column(nullable = false)
    private boolean enabled;

    public Long getId() { return id; }
    public String getSourceKey() { return sourceKey; }
    public String getSourceUrl() { return sourceUrl; }
    public String getTargetUrl() { return targetUrl; }
    public int getStatusCode() { return statusCode; }
    public boolean isEnabled() { return enabled; }

    public void configure(String sourceKey, String sourceUrl, String targetUrl, int statusCode, boolean enabled) {
        this.sourceKey = sourceKey;
        this.sourceUrl = sourceUrl;
        this.targetUrl = targetUrl;
        this.statusCode = statusCode;
        this.enabled = enabled;
    }
}

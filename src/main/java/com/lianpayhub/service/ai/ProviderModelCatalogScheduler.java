package com.lianpayhub.service.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ProviderModelCatalogScheduler {
    private static final Logger log = LoggerFactory.getLogger(ProviderModelCatalogScheduler.class);
    private final ProviderModelCatalogService catalogs;
    @Value("${lianpayhub.ai.model-pricing-refresh-ms:21600000}") private long refreshMs;
    @Value("${lianpayhub.ai.model-pricing-retry-ms:300000}") private long retryMs;
    public ProviderModelCatalogScheduler(ProviderModelCatalogService catalogs) { this.catalogs = catalogs; }
    @Scheduled(fixedDelayString = "${lianpayhub.ai.model-pricing-scan-ms:60000}", initialDelay = 10000)
    public void refresh() {
        try { catalogs.refreshDue(refreshMs, retryMs); }
        catch (RuntimeException ex) { log.warn("Provider model catalog refresh failed ({})", ex.getClass().getSimpleName()); }
    }
}

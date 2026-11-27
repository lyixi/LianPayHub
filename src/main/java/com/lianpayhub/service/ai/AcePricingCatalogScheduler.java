package com.lianpayhub.service.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class AcePricingCatalogScheduler {
    private static final Logger log = LoggerFactory.getLogger(AcePricingCatalogScheduler.class);
    private final AcePricingCatalogService catalogService;

    public AcePricingCatalogScheduler(AcePricingCatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @Scheduled(fixedDelayString = "${lianpayhub.ai.ace-pricing-refresh-ms:21600000}", initialDelay = 5000)
    public void refreshCatalog() {
        try {
            catalogService.refresh();
        } catch (RuntimeException ex) {
            log.warn("ACE Data model price refresh failed: {}", ex.getMessage());
        }
    }
}

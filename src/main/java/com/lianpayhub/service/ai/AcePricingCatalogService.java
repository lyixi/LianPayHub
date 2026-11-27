package com.lianpayhub.service.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.AceCreditRate;
import com.lianpayhub.domain.ai.AceModelPrice;
import com.lianpayhub.repository.AceCreditRateRepository;
import com.lianpayhub.repository.AceModelPriceRepository;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

@Service
public class AcePricingCatalogService {
    public static final String CATALOG_URL = "https://platform.acedata.cloud/api/v1/models/catalog/";
    private final ObjectMapper mapper;
    private final AceModelPriceRepository modelRepository;
    private final AceCreditRateRepository rateRepository;
    private final RestTemplate client;

    public AcePricingCatalogService(ObjectMapper mapper, AceModelPriceRepository modelRepository,
                                    AceCreditRateRepository rateRepository) {
        this.mapper = mapper;
        this.modelRepository = modelRepository;
        this.rateRepository = rateRepository;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10000);
        factory.setReadTimeout(20000);
        this.client = new RestTemplate(factory);
    }

    @Transactional
    public Map<String, Object> refresh() {
        ResponseEntity<byte[]> response = client.getForEntity(CATALOG_URL, byte[].class);
        JsonNode root;
        try {
            root = mapper.readTree(response.getBody());
        } catch (IOException | RuntimeException ex) {
            throw new BusinessException(ErrorCode.SERVER_ERROR, "ACE Data 模型价格目录无法解析");
        }
        JsonNode items = root.path("items");
        JsonNode rates = root.path("rates");
        if (!items.isArray() || items.isEmpty() || !rates.isArray()) {
            throw new BusinessException(ErrorCode.SERVER_ERROR, "ACE Data 模型价格目录格式不完整");
        }

        Set<String> currentKeys = new HashSet<String>();
        for (JsonNode item : items) {
            String key = item.path("key").asText(item.path("id").asText("")).trim();
            String name = item.path("name").asText(item.path("id").asText("")).trim();
            if (key.isEmpty() || name.isEmpty()) continue;
            currentKeys.add(key);
            AceModelPrice price = modelRepository.findByModelKey(key).orElseGet(() ->
                    new AceModelPrice(key, name, null, "unknown", null, null, "{}"));
            try {
                price.update(name, text(item, "provider"), text(item, "modality"), text(item, "unit"),
                        text(item.path("pricing"), "kind"), mapper.writeValueAsString(
                                item.hasNonNull("pricing") ? item.get("pricing") : mapper.getNodeFactory().nullNode()));
            } catch (IOException ex) {
                throw new BusinessException(ErrorCode.SERVER_ERROR, "ACE Data 模型价格无法保存");
            }
            modelRepository.save(price);
        }
        for (AceModelPrice old : modelRepository.findAll()) {
            if (old.isActive() && !currentKeys.contains(old.getModelKey())) old.deactivate();
        }
        for (JsonNode rate : rates) {
            String sourceId = text(rate, "id");
            if (sourceId == null) continue;
            BigDecimal amount = decimal(rate, "amount");
            BigDecimal price = decimal(rate, "price");
            BigDecimal unitRate = decimal(rate, "rate");
            if (amount == null || price == null || unitRate == null) continue;
            AceCreditRate existing = rateRepository.findBySourceId(sourceId)
                    .orElseGet(() -> new AceCreditRate(sourceId, amount, price, unitRate));
            existing.update(amount, price, unitRate);
            rateRepository.save(existing);
        }
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("modelCount", currentKeys.size());
        result.put("rateCount", rates.size());
        result.put("syncedAt", java.time.LocalDateTime.now());
        return result;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> catalog() {
        List<AceModelPrice> models = modelRepository.findByActiveTrueOrderByModalityAscModelNameAsc();
        List<AceCreditRate> rates = rateRepository.findAllByOrderByAmountAsc();
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("models", models);
        result.put("rates", rates);
        result.put("modelCount", models.size());
        result.put("syncedAt", models.stream().map(AceModelPrice::getLastSyncedAt).filter(Objects::nonNull)
                .max(Comparator.naturalOrder()).orElse(null));
        return result;
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? null : value.asText();
    }

    private BigDecimal decimal(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isNumber() ? value.decimalValue() : null;
    }
}

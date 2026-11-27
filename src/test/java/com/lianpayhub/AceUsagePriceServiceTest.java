package com.lianpayhub;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.domain.ai.AceModelPrice;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.repository.AceModelPriceRepository;
import com.lianpayhub.service.ai.AceDataService;
import com.lianpayhub.service.ai.AceUsagePriceService;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AceUsagePriceServiceTest {
    private AceModelPriceRepository repository;
    private AceDataService aceDataService;
    private AceUsagePriceService service;
    private AiProviderConfig platform;

    @BeforeEach void setUp() {
        repository = mock(AceModelPriceRepository.class);
        aceDataService = mock(AceDataService.class);
        service = new AceUsagePriceService(repository, new ObjectMapper(), aceDataService);
        platform = new AiProviderConfig("acedata", "ACE", "https://api.acedata.cloud", null,
                "{\"defaultModel\":\"gpt-priced\",\"acePointPricing\":{\"creditToPoints\":1.5}}", "{}");
    }

    @Test void billsTokenUsageByAceInputOutputRatesAndMultiplier() {
        when(repository.findByActiveTrueOrderByModalityAscModelNameAsc()).thenReturn(Collections.singletonList(
                new AceModelPrice("chat:gpt-priced", "gpt-priced", "OpenAI", "chat", "1M tokens", "tokens",
                        "{\"kind\":\"tokens\",\"input_credits\":10,\"output_credits\":20}")));
        Object response = Collections.singletonMap("usage", Collections.singletonMap("prompt_tokens", 100000));
        java.util.Map<String, Object> usage = new java.util.LinkedHashMap<String, Object>();
        usage.put("prompt_tokens", 100000); usage.put("completion_tokens", 200000);
        java.util.Map<String, Object> result = new java.util.LinkedHashMap<String, Object>(); result.put("usage", usage);
        AceUsagePriceService.Quote quote = service.quote(platform, "openai-chat-completions",
                Collections.singletonMap("model", "gpt-priced"), result);
        assertEquals(0, new java.math.BigDecimal("7.5").compareTo(quote.getPoints()));
        assertEquals("5.000000000000", quote.getAceCredits().toPlainString());
    }

    @Test void rejectsMeteredMediaWhenCatalogOnlyProvidesAnEstimatedRange() {
        when(repository.findByActiveTrueOrderByModalityAscModelNameAsc()).thenReturn(Collections.singletonList(
                new AceModelPrice("video:video-priced", "video-priced", "Video Lab", "video", "per second", "metered",
                        "{\"kind\":\"metered\",\"min_credits\":0.2,\"max_credits\":0.5}")));
        assertThrows(BusinessException.class, () -> service.quote(platform, "veo-videos",
                new java.util.HashMap<String, Object>() {{ put("model", "video-priced"); put("duration", 5); }},
                Collections.singletonMap("task_id", "task")));
    }

    @Test void billsFixedVideoPriceByDurationAndRejectsMissingDuration() {
        when(repository.findByActiveTrueOrderByModalityAscModelNameAsc()).thenReturn(Collections.singletonList(
                new AceModelPrice("video:video-priced", "video-priced", "Video Lab", "video", "per second", "unit",
                        "{\"kind\":\"unit\",\"min_credits\":0.5,\"max_credits\":0.5}")));
        Map<String, Object> parameters = new HashMap<String, Object>();
        parameters.put("model", "video-priced");
        parameters.put("duration", 5);
        AceUsagePriceService.Quote quote = service.quote(platform, "veo-videos", parameters, null);
        assertEquals("2.5", quote.getAceCredits().stripTrailingZeros().toPlainString());
        assertThrows(BusinessException.class, () -> service.quote(platform, "veo-videos",
                Collections.singletonMap("model", "video-priced"), null));
    }

    @Test void embeddingUsesInputOnlyCatalogPriceAndNeverCountsVectorAsOutput() {
        when(repository.findByActiveTrueOrderByModalityAscModelNameAsc()).thenReturn(Collections.singletonList(
                new AceModelPrice("embedding:text-embedding-3-small", "text-embedding-3-small", "OpenAI", "embedding",
                        "1M tokens", "tokens", "{\"kind\":\"tokens\",\"input_credits\":0.028}")));
        Map<String, Object> parameters = new HashMap<String, Object>();
        parameters.put("model", "text-embedding-3-small");
        parameters.put("input", "test text");
        AceUsagePriceService.Quote estimate = service.quote(platform, "openai-embeddings", parameters, null);
        assertEquals(0, new java.math.BigDecimal("0.000001").compareTo(estimate.getPoints()));

        Map<String, Object> usage = Collections.singletonMap("prompt_tokens", 100000);
        Map<String, Object> vector = Collections.singletonMap("embedding", Arrays.asList(0.1, 0.2, 0.3));
        Map<String, Object> response = new HashMap<String, Object>();
        response.put("usage", usage);
        response.put("data", Collections.singletonList(vector));
        AceUsagePriceService.Quote actual = service.quote(platform, "openai-embeddings", parameters, response);
        assertEquals("0.002800000000", actual.getAceCredits().toPlainString());
        assertEquals(0, new java.math.BigDecimal("0.0042").compareTo(actual.getPoints()));

        when(repository.findByActiveTrueOrderByModalityAscModelNameAsc()).thenReturn(Collections.singletonList(
                new AceModelPrice("embedding:text-embedding-3-small", "text-embedding-3-small", "OpenAI", "embedding",
                        "1M tokens", "tokens", "{\"kind\":\"tokens\",\"input_credits\":0.028,\"output_credits\":100}")));
        assertEquals(actual.getAceCredits(), service.quote(platform, "openai-embeddings", parameters, response).getAceCredits());
    }

    @Test void embeddingResponseWithoutTokenUsageIsNotSilentlyEstimated() {
        when(repository.findByActiveTrueOrderByModalityAscModelNameAsc()).thenReturn(Collections.singletonList(
                new AceModelPrice("embedding:text-embedding-3-small", "text-embedding-3-small", "OpenAI", "embedding",
                        "1M tokens", "tokens", "{\"kind\":\"tokens\",\"input_credits\":0.028}")));
        Map<String, Object> parameters = new HashMap<String, Object>();
        parameters.put("model", "text-embedding-3-small");
        parameters.put("input", "test text");
        assertThrows(BusinessException.class, () -> service.quote(platform, "openai-embeddings", parameters,
                Collections.singletonMap("data", Collections.singletonList(Collections.singletonMap("embedding", Arrays.asList(0.1, 0.2))))));
    }

    @Test void usesDocumentedOperationDefaultModelWhenRequestOmitsModel() {
        Map<String, Object> modelSchema = new HashMap<String, Object>();
        modelSchema.put("default", "gpt-priced");
        Map<String, Object> properties = new HashMap<String, Object>();
        properties.put("model", modelSchema);
        Map<String, Object> schema = new HashMap<String, Object>();
        schema.put("properties", properties);
        Map<String, Object> operation = new HashMap<String, Object>();
        operation.put("id", "openai-chat-completions");
        operation.put("schema", schema);
        when(aceDataService.operations()).thenReturn(Collections.singletonList(operation));
        when(repository.findByActiveTrueOrderByModalityAscModelNameAsc()).thenReturn(Collections.singletonList(
                new AceModelPrice("chat:gpt-priced", "gpt-priced", "OpenAI", "chat", "1M tokens", "tokens",
                        "{\"kind\":\"tokens\",\"input_credits\":10,\"output_credits\":20}")));
        Map<String, Object> usage = new HashMap<String, Object>();
        usage.put("prompt_tokens", 100000);
        usage.put("completion_tokens", 0);
        AceUsagePriceService.Quote quote = service.quote(platform, "openai-chat-completions",
                Collections.<String, Object>emptyMap(), Collections.singletonMap("usage", usage));
        assertEquals("gpt-priced", quote.getModelName());
        assertEquals(0, new java.math.BigDecimal("1.5").compareTo(quote.getPoints()));
    }

    @Test void retrievalOperationsAreFreeAndUnknownModelIsRejected() {
        assertEquals(0, java.math.BigDecimal.ZERO.compareTo(service.quote(platform, "veo-tasks", null, null).getPoints()));
        when(repository.findByActiveTrueOrderByModalityAscModelNameAsc()).thenReturn(Arrays.asList());
        assertThrows(BusinessException.class, () -> service.quote(platform, "openai-chat-completions",
                Collections.singletonMap("model", "missing"), null));
    }
}

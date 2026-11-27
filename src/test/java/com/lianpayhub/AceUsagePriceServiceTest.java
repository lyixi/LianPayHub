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
        assertEquals(8, quote.getPoints());
        assertEquals("5.000000000000", quote.getAceCredits().toPlainString());
    }

    @Test void billsMeteredMediaUsingRequestedDuration() {
        when(repository.findByActiveTrueOrderByModalityAscModelNameAsc()).thenReturn(Collections.singletonList(
                new AceModelPrice("video:video-priced", "video-priced", "Video Lab", "video", "per second", "metered",
                        "{\"kind\":\"metered\",\"min_credits\":0.2,\"max_credits\":0.5}")));
        AceUsagePriceService.Quote quote = service.quote(platform, "veo-videos",
                new java.util.HashMap<String, Object>() {{ put("model", "video-priced"); put("duration", 5); }},
                Collections.singletonMap("task_id", "task"));
        assertEquals(4, quote.getPoints());
        assertEquals("2.5", quote.getAceCredits().stripTrailingZeros().toPlainString());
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
        assertEquals(2, quote.getPoints());
    }

    @Test void retrievalOperationsAreFreeAndUnknownModelIsRejected() {
        assertEquals(0, service.quote(platform, "veo-tasks", null, null).getPoints());
        when(repository.findByActiveTrueOrderByModalityAscModelNameAsc()).thenReturn(Arrays.asList());
        assertThrows(BusinessException.class, () -> service.quote(platform, "openai-chat-completions",
                Collections.singletonMap("model", "missing"), null));
    }
}

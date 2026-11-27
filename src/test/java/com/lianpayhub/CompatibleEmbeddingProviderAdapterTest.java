package com.lianpayhub;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.service.ai.AiPointService;
import com.lianpayhub.service.ai.provider.CompatibleEmbeddingProviderAdapter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class CompatibleEmbeddingProviderAdapterTest {
    @Test void postsStandardEmbeddingRequestWithPlatformKey() {
        AiPointService points = mock(AiPointService.class);
        CompatibleEmbeddingProviderAdapter adapter = new CompatibleEmbeddingProviderAdapter(points, new ObjectMapper());
        MockRestServiceServer server = MockRestServiceServer.createServer(
                (RestTemplate) ReflectionTestUtils.getField(adapter, "client"));
        server.expect(requestTo("https://vendor.test/v1/embeddings"))
                .andExpect(header("Authorization", "Bearer secret"))
                .andExpect(jsonPath("$.model").value("embed-small"))
                .andExpect(jsonPath("$.input").value("hello"))
                .andRespond(withSuccess("{\"data\":[{\"index\":0,\"embedding\":[0.1]}],"
                        + "\"usage\":{\"prompt_tokens\":2,\"total_tokens\":2}}", MediaType.APPLICATION_JSON));
        when(points.executeTokenPricedEmbedding(anyLong(), anyString(), any(), anyString(), any(), anyString(), any()))
                .thenAnswer(call -> ((Supplier<Map<String, Object>>) call.getArgument(6)).get());
        AiProviderConfig platform = new AiProviderConfig("compatible", "Vendor", "https://vendor.test/v1/", null,
                "{}", "{\"apiKey\":\"secret\"}");
        Map<String, Object> parameters = new LinkedHashMap<String, Object>();
        parameters.put("model", "embed-small"); parameters.put("input", "hello");

        Map<String, Object> result = adapter.embed(7L, "app-a", platform, parameters, "request-1");

        assertEquals(2, ((Map<?, ?>) result.get("usage")).get("prompt_tokens"));
        server.verify();
    }
}

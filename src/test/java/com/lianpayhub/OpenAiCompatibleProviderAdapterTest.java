package com.lianpayhub;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.service.ai.AiChatResult;
import com.lianpayhub.service.ai.provider.OpenAiCompatibleProviderAdapter;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OpenAiCompatibleProviderAdapterTest {
    @Test
    void convertsUnifiedChatToOpenAiCompatibleRequest() {
        OpenAiCompatibleProviderAdapter adapter = new OpenAiCompatibleProviderAdapter(new ObjectMapper());
        MockRestServiceServer server = MockRestServiceServer.createServer(
                (RestTemplate) ReflectionTestUtils.getField(adapter, "client"));
        server.expect(requestTo("https://vendor.test/v1/chat/completions"))
                .andExpect(jsonPath("$.model").value("gpt-main"))
                .andExpect(jsonPath("$.messages[0].content").value("Hello"))
                .andRespond(withSuccess("{\"id\":\"upstream-1\",\"choices\":[{\"message\":{\"content\":\"Reply\"}}],"
                        + "\"usage\":{\"prompt_tokens\":4,\"completion_tokens\":7}}", MediaType.APPLICATION_JSON));
        AiProviderConfig provider = new AiProviderConfig("compatible", "Vendor", "https://vendor.test/v1/", null,
                "{}", "{\"apiKey\":\"test\"}");

        AiChatResult result = adapter.chat(provider, "test", "gpt-main", "Hello", false, null);

        server.verify();
        assertEquals("Reply", result.getContent());
        assertEquals("gpt-main", result.getModel());
        assertEquals(7, result.getUsage().get("completion_tokens"));
    }
}

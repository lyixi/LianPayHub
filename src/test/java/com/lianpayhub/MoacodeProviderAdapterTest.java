package com.lianpayhub;

import com.lianpayhub.common.error.*;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.service.ai.AiChatResult;
import com.lianpayhub.service.ai.provider.MoacodeProviderAdapter;
import org.junit.jupiter.api.*;
import org.springframework.http.*;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class MoacodeProviderAdapterTest {
    MoacodeProviderAdapter adapter;
    MockRestServiceServer server;
    static String j(String s) { return s.replace('\'', '"'); }
    @BeforeEach void setup() {
        adapter = new MoacodeProviderAdapter();
        server = MockRestServiceServer.createServer((RestTemplate) ReflectionTestUtils.getField(adapter, "restTemplate"));
    }
    AiProviderConfig platform(String json) {
        return new AiProviderConfig("moacode", "MoaCode", "https://vendor.test/v1/", null, j(json), "{}");
    }
    @Test void generatesGeminiImageAndKeepsBillableUsage() {
        server.expect(requestTo("https://vendor.test/v1beta/models/gemini-3-pro-image:generateContent"))
                .andExpect(header("x-goog-api-key", "test"))
                .andExpect(jsonPath("$.generationConfig.responseModalities[1]").value("IMAGE"))
                .andRespond(withSuccess(j("{'responseId':'img-1','candidates':[{'finishReason':'STOP','content':"
                        + "{'parts':[{'inlineData':{'mimeType':'image/png','data':'aGVsbG8='}}]}}],"
                        + "'usageMetadata':{'promptTokenCount':9,'candidatesTokenCount':30,'thoughtsTokenCount':2}}"),
                        MediaType.APPLICATION_JSON));
        AiChatResult result = adapter.generateImage(platform("{}"), "test", "gemini-3-pro-image", "A blue circle", null);
        assertEquals("data:image/png;base64,aGVsbG8=", result.getContent());
        assertEquals(32L, result.getUsage().get("completion_tokens"));
        server.verify();
    }

    @Test void defaultsToResponsesAndConvertsImagesAndPreservesUsage() {
        server.expect(requestTo("https://vendor.test/v1/responses"))
                .andExpect(header("Authorization", "Bearer test"))
                .andExpect(jsonPath("$.model").value("model-a"))
                .andExpect(jsonPath("$.input[0].content[0].type").value("input_text"))
                .andExpect(jsonPath("$.input[0].content[1].image_url").value("https://image.test/a.png"))
                .andExpect(jsonPath("$.stream").value(false))
                .andRespond(withSuccess(j("{'id':'resp-1','status':'completed','output':["
                        + "{'type':'reasoning','summary':[]},{'type':'message','content':["
                        + "{'type':'output_text','text':'Hello'},{'type':'output_text','text':' world'}]}],"
                        + "'usage':{'input_tokens':100,'output_tokens':20,'input_tokens_details':{'cached_tokens':40}}}"), MediaType.APPLICATION_JSON));
        AiChatResult result = adapter.chat(platform("{}"), "test", "model-a", "Hi", false, "https://image.test/a.png");
        assertEquals("Hello world", result.getContent());
        assertEquals("resp-1", result.getRequestId());
        assertEquals(100, result.getUsage().get("input_tokens"));
        assertFalse(result.isStream()); server.verify();
    }
    @Test void sendsChatCompletionsOnlyWhenExplicitlySelected() {
        server.expect(requestTo("https://vendor.test/v1/chat/completions"))
                .andExpect(jsonPath("$.messages[0].content").value("Hi"))
                .andRespond(withSuccess(j("{'id':'chat-1','choices':[{'message':{'content':'OK'}}],"
                        + "'usage':{'prompt_tokens':10,'completion_tokens':5}}"), MediaType.APPLICATION_JSON));
        AiChatResult result = adapter.chat(platform("{'apiType':'chat_completions'}"), "test", "model-a", "Hi", false, null);
        assertEquals("OK", result.getContent());
        assertEquals(5, result.getUsage().get("completion_tokens")); server.verify();
    }

    @RepeatedTest(5)
    void forwardsMessagesLimitAndJsonFormatToResponses() throws Exception {
        server.expect(requestTo("https://vendor.test/v1/responses"))
                .andExpect(jsonPath("$.input[0].role").value("system"))
                .andExpect(jsonPath("$.input[1].content").value("Return JSON"))
                .andExpect(jsonPath("$.max_output_tokens").value(512))
                .andExpect(jsonPath("$.text.format.type").value("json_object"))
                .andRespond(withSuccess("{\"status\":\"completed\",\"output_text\":\"{\\\"ok\\\":true}\","
                        + "\"usage\":{\"input_tokens\":10,\"output_tokens\":6}}", MediaType.APPLICATION_JSON));
        assertEquals("{\"ok\":true}", adapter.chat(platform("{}"), "test", "gpt-6.1-sol", jsonRequest()).getContent());
        server.verify();
    }

    @Test void sendsJsonFormatAndLimitToChatCompletions() throws Exception {
        server.expect(requestTo("https://vendor.test/v1/chat/completions"))
                .andExpect(jsonPath("$.messages[0].role").value("system"))
                .andExpect(jsonPath("$.max_completion_tokens").value(512))
                .andExpect(jsonPath("$.response_format.type").value("json_object"))
                .andRespond(withSuccess("{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"{}\"}}],"
                        + "\"usage\":{\"prompt_tokens\":10,\"completion_tokens\":1}}", MediaType.APPLICATION_JSON));
        assertEquals("{}", adapter.chat(platform("{'apiType':'chat_completions'}"), "test", "gpt-6.1-sol", jsonRequest()).getContent());
        server.verify();
    }

    @Test void forwardsSchemaToBothGptProtocols() throws Exception {
        com.lianpayhub.web.api.AiChatRequest request = new com.fasterxml.jackson.databind.ObjectMapper()
                .readValue(j("{'appId':'1003','message':'Summarize','response_format':{'type':'json_schema',"
                        + "'json_schema':{'name':'summary','schema':{'type':'object'}}}}"),
                        com.lianpayhub.web.api.AiChatRequest.class);
        for (boolean responses : new boolean[] {true, false}) {
            server.reset();
            String format = responses ? "$.text.format" : "$.response_format";
            String schema = responses ? format : format + ".json_schema";
            server.expect(requestTo("https://vendor.test/v1/" + (responses ? "responses" : "chat/completions")))
                    .andExpect(jsonPath(format + ".type").value("json_schema"))
                    .andExpect(jsonPath(schema + ".name").value("summary"))
                    .andExpect(jsonPath(schema + ".schema.type").value("object"))
                    .andExpect(jsonPath(schema + ".strict").value(true))
                    .andRespond(withSuccess(responses
                            ? j("{'status':'completed','output_text':'{}','usage':{'input_tokens':10,'output_tokens':1}}")
                            : j("{'choices':[{'finish_reason':'stop','message':{'content':'{}'}}],"
                                    + "'usage':{'prompt_tokens':10,'completion_tokens':1}}"), MediaType.APPLICATION_JSON));
            String config = responses ? "{}" : "{'apiType':'chat_completions'}";
            assertEquals("{}", adapter.chat(platform(config), "test", "gpt-6.1-sol", request).getContent());
            server.verify();
        }
    }

    @Test void rejectsInvalidJsonAndIncompleteResponses() throws Exception {
        String[] bodies = {
            "{\"status\":\"completed\",\"output_text\":\"Plain text\"}",
            "{\"status\":\"completed\",\"output_text\":\"{} trailing\"}",
            "{\"status\":\"completed\",\"output_text\":\"[]\"}",
            "{\"status\":\"incomplete\",\"output_text\":\"{}\"}",
            "{\"status\":\"completed\",\"output\":[{\"type\":\"message\",\"content\":[{\"type\":\"refusal\"}]}]}"
        };
        for (String body : bodies) {
            server.reset();
            server.expect(requestTo("https://vendor.test/v1/responses"))
                    .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
            assertEquals(ErrorCode.AI_INVALID_JSON_OUTPUT, assertThrows(BusinessException.class,
                    () -> adapter.chat(platform("{}"), "test", "gpt-6.1-sol", jsonRequest())).errorCode());
            server.verify();
        }
    }

    private com.lianpayhub.web.api.AiChatRequest jsonRequest() throws Exception {
        return new com.fasterxml.jackson.databind.ObjectMapper().readValue(j("{'appId':'1003',"
                + "'messages':[{'role':'system','content':'Follow the requested format'},"
                + "{'role':'user','content':'Return JSON'}],'max_tokens':512,"
                + "'response_format':{'type':'json_object'}}"), com.lianpayhub.web.api.AiChatRequest.class);
    }
    @Test void incompleteResponseFailsWithoutFallingBackAndCreatingAnotherCharge() {
        server.expect(requestTo("https://vendor.test/v1/responses"))
                .andRespond(withSuccess(j("{'status':'incomplete','output_text':'partial'}"), MediaType.APPLICATION_JSON));
        assertThrows(BusinessException.class, () -> adapter.chat(platform("{}"), "test", "model-a", "Hi", false, null));
        server.verify();
    }
    @Test void returnsStableRateLimitWithoutExposingRemoteBody() {
        server.expect(requestTo("https://vendor.test/v1/responses"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).body("secret-api-key"));
        BusinessException error = assertThrows(BusinessException.class,
                () -> adapter.chat(platform("{}"), "test", "model-a", "Hi", false, null));
        assertFalse(error.getMessage().contains("secret"));
        assertEquals(ErrorCode.AI_RATE_LIMITED, error.errorCode()); server.verify();
    }
    @Test void unknownProtocolNeverCallsUpstream() {
        assertThrows(BusinessException.class, () -> adapter.chat(platform("{'apiType':'invalid'}"), "test", "m", "Hi", false, null));
        server.verify();
    }
    @Test void rootBaseUrlAndBearerPrefixAreNormalized() {
        server.expect(requestTo("https://vendor.test/v1/responses"))
                .andExpect(header("Authorization", "Bearer test"))
                .andRespond(withSuccess(j("{'status':'completed','output_text':'OK','usage':{'input_tokens':1,'output_tokens':1}}"), MediaType.APPLICATION_JSON));
        AiProviderConfig p = new AiProviderConfig("moacode", "Moa", "https://vendor.test/", null, "{}", "{}");
        assertEquals("OK", adapter.chat(p, "Bearer test", "gpt-6.2-sol", "Hi", false, null).getContent()); server.verify();
    }
    @Test void claudeUsesMessagesAndNormalizesSeparateCacheTokensIntoTotalInput() {
        server.expect(requestTo("https://vendor.test/v1/messages"))
                .andExpect(header("x-api-key", "test"))
                .andExpect(header("anthropic-version", "2023-06-01"))
                .andExpect(jsonPath("$.messages[0].content").value("Hi"))
                .andExpect(jsonPath("$.max_tokens").value(1024))
                .andRespond(withSuccess(j("{'id':'msg-1','content':[{'type':'text','text':'OK'}],"
                        + "'usage':{'input_tokens':10,'output_tokens':5,'cache_read_input_tokens':20,'cache_creation_input_tokens':30}}"), MediaType.APPLICATION_JSON));
        AiChatResult result = adapter.chat(platform("{'apiType':'responses'}"), "test", "claude-sonnet-5", "Hi", false, null);
        assertEquals("OK", result.getContent()); assertEquals(60L, result.getUsage().get("prompt_tokens"));
        assertEquals(5L, result.getUsage().get("completion_tokens")); server.verify();
    }

    @Test void geminiUsesNativeEndpointInlineImageAndAccountsForThinkingAndCache() {
        server.expect(requestTo("https://vendor.test/v1beta/models/gemini-4-neon:generateContent"))
                .andExpect(header("x-goog-api-key", "test"))
                .andExpect(header("Authorization", "Bearer test"))
                .andExpect(jsonPath("$.contents[0].role").value("user"))
                .andExpect(jsonPath("$.contents[0].parts[0].text").value("Hi"))
                .andExpect(jsonPath("$.contents[0].parts[1].inlineData.mimeType").value("image/png"))
                .andExpect(jsonPath("$.contents[0].parts[1].inlineData.data").value("aGVsbG8="))
                .andExpect(jsonPath("$.messages").doesNotExist())
                .andExpect(jsonPath("$.model").doesNotExist())
                .andRespond(withSuccess(j("{'responseId':'gem-1','candidates':[{'finishReason':'STOP','content':{'parts':["
                        + "{'thought':true,'text':'private reasoning'},{'text':'Hello'},{'text':' world'}]}}],"
                        + "'usageMetadata':{'promptTokenCount':100,'candidatesTokenCount':20,'thoughtsTokenCount':30,'cachedContentTokenCount':40}}"), MediaType.APPLICATION_JSON));
        AiChatResult result = adapter.chat(platform("{'apiType':'chat_completions'}"), "test", "gemini-4-neon", "Hi", false, "data:image/png;base64,aGVsbG8=");
        assertEquals("Hello world", result.getContent()); assertEquals("gem-1", result.getRequestId());
        assertEquals(100L, result.getUsage().get("prompt_tokens"));
        assertEquals(50L, result.getUsage().get("completion_tokens"));
        assertEquals(150L, result.getUsage().get("total_tokens"));
        assertEquals(40L, ((java.util.Map<?, ?>) result.getUsage().get("prompt_tokens_details")).get("cached_tokens"));
        server.verify();
    }
    @Test void geminiForwardsImageReferenceWithoutDownloadingIt() {
        server.expect(requestTo("https://vendor.test/v1beta/models/gemini-4-neon:generateContent"))
                .andExpect(jsonPath("$.contents[0].parts[1].fileData.fileUri").value("https://image.test/a.png"))
                .andRespond(withSuccess(j("{'candidates':[{'finishReason':'STOP','content':{'parts':[{'text':'OK'}]}}],"
                        + "'usageMetadata':{'promptTokenCount':1,'candidatesTokenCount':2}}"), MediaType.APPLICATION_JSON));
        assertEquals("OK", adapter.chat(platform("{}"), "test", "gemini-4-neon", "Hi", false, "https://image.test/a.png").getContent());
        server.verify();
    }
    @Test void geminiRejectsUnsafeModelOrMalformedImageBeforeSendingRequest() {
        for (String model : new String[]{"gemini-test?key=secret", "gemini-test/../../models"})
            assertThrows(BusinessException.class, () -> adapter.chat(platform("{}"), "test", model, "Hi", false, null));
        assertThrows(BusinessException.class, () -> adapter.chat(platform("{}"), "test", "gemini-4-neon", "Hi", false, "data:image/png;base64,invalid!"));
        server.verify();
    }
    @Test void geminiRefusesPartialBlockedMissingOrInvalidUsageWithoutFallback() {
        String[] invalid = {
            "{'candidates':[{'finishReason':'MAX_TOKENS','content':{'parts':[{'text':'partial'}]}}]}",
            "{'promptFeedback':{'blockReason':'SAFETY'}}",
            "{'candidates':[{'finishReason':'STOP','content':{'parts':[{'text':'OK'}]}}]}",
            "{'candidates':[{'finishReason':'STOP','content':{'parts':[{'text':'OK'}]}}],'usageMetadata':{'promptTokenCount':10,'candidatesTokenCount':-1}}",
            "{'candidates':[{'finishReason':'STOP','content':{'parts':[{'text':'OK'}]}}],'usageMetadata':{'promptTokenCount':10,'candidatesTokenCount':2,'cachedContentTokenCount':11}}",
            "{'candidates':[{'finishReason':'STOP','content':{'parts':[{'text':'OK'}]}}],'usageMetadata':{'promptTokenCount':1,'candidatesTokenCount':9223372036854775807,'thoughtsTokenCount':1}}"
        };
        for (String body : invalid) server.expect(requestTo("https://vendor.test/v1beta/models/gemini-4-neon:generateContent"))
                .andRespond(withSuccess(j(body), MediaType.APPLICATION_JSON));
        for (String ignored : invalid)
            assertThrows(BusinessException.class, () -> adapter.chat(platform("{}"), "test", "gemini-4-neon", "Hi", false, null));
        server.verify();
    }
}

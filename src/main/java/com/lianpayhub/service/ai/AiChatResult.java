package com.lianpayhub.service.ai;

public class AiChatResult {
    private final String providerCode;
    private final String model;
    private final boolean stream;
    private final String content;
    private final String requestId;
    private final java.util.Map<String, Object> usage;
    private final String providerRequestId;
    private final java.util.Map<String, Object> billing;

    public AiChatResult(String providerCode, String model, boolean stream, String content) {
        this(providerCode, model, stream, content, null);
    }

    public AiChatResult(String providerCode, String model, boolean stream, String content, String requestId) {
        this(providerCode, model, stream, content, requestId, null);
    }

    public AiChatResult(String providerCode, String model, boolean stream, String content, String requestId,
                        java.util.Map<String, Object> usage) {
        this.providerCode = providerCode;
        this.model = model;
        this.stream = stream;
        this.content = content;
        this.requestId = requestId;
        this.usage = usage;
        this.providerRequestId = null;
        this.billing = null;
    }

    public AiChatResult(AiChatResult upstream, String requestId, java.util.Map<String, Object> billing) {
        this.providerCode = upstream.providerCode;
        this.model = upstream.model;
        this.stream = upstream.stream;
        this.content = upstream.content;
        this.requestId = requestId;
        this.usage = upstream.usage;
        this.providerRequestId = upstream.requestId;
        this.billing = billing;
    }

    @com.fasterxml.jackson.annotation.JsonCreator
    public AiChatResult(@com.fasterxml.jackson.annotation.JsonProperty("providerCode") String providerCode,
                        @com.fasterxml.jackson.annotation.JsonProperty("model") String model,
                        @com.fasterxml.jackson.annotation.JsonProperty("stream") boolean stream,
                        @com.fasterxml.jackson.annotation.JsonProperty("content") String content,
                        @com.fasterxml.jackson.annotation.JsonProperty("requestId") String requestId,
                        @com.fasterxml.jackson.annotation.JsonProperty("usage") java.util.Map<String, Object> usage,
                        @com.fasterxml.jackson.annotation.JsonProperty("providerRequestId") String providerRequestId,
                        @com.fasterxml.jackson.annotation.JsonProperty("billing") java.util.Map<String, Object> billing) {
        this.providerCode = providerCode;
        this.model = model;
        this.stream = stream;
        this.content = content;
        this.requestId = requestId;
        this.usage = usage;
        this.providerRequestId = providerRequestId;
        this.billing = billing;
    }

    public String getProviderCode() { return providerCode; }
    public String getModel() { return model; }
    public boolean isStream() { return stream; }
    public String getContent() { return content; }
    public String getRequestId() { return requestId; }
    public java.util.Map<String, Object> getUsage() { return usage; }
    public String getProviderRequestId() { return providerRequestId; }
    public java.util.Map<String, Object> getBilling() { return billing; }
}

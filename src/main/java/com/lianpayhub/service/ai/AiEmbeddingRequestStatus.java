package com.lianpayhub.service.ai;

import java.time.LocalDateTime;

public class AiEmbeddingRequestStatus {
    private final String requestId;
    private final String status;
    private final AiEmbeddingResult result;
    private final Integer errorCode;
    private final String errorMessage;
    private final LocalDateTime createdAt;

    public AiEmbeddingRequestStatus(String requestId, String status, AiEmbeddingResult result,
                                    Integer errorCode, String errorMessage, LocalDateTime createdAt) {
        this.requestId = requestId; this.status = status; this.result = result;
        this.errorCode = errorCode; this.errorMessage = errorMessage; this.createdAt = createdAt;
    }
    public String getRequestId() { return requestId; }
    public String getStatus() { return status; }
    public AiEmbeddingResult getResult() { return result; }
    public Integer getErrorCode() { return errorCode; }
    public String getErrorMessage() { return errorMessage; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}

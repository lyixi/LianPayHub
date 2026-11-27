package com.lianpayhub.service.ai;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

@Schema(description = "托管 AI 请求状态；IN_PROGRESS/UNKNOWN 不应以相同或新幂等键自动重试")
public class AiChatRequestStatus {
    private final String requestId;
    private final String status;
    private final AiChatResult result;
    private final Integer errorCode;
    private final String errorMessage;
    private final LocalDateTime createdAt;

    public AiChatRequestStatus(String requestId, String status, AiChatResult result, Integer errorCode,
                               String errorMessage, LocalDateTime createdAt) {
        this.requestId = requestId; this.status = status; this.result = result;
        this.errorCode = errorCode; this.errorMessage = errorMessage; this.createdAt = createdAt;
    }
    public String getRequestId() { return requestId; }
    public String getStatus() { return status; }
    public AiChatResult getResult() { return result; }
    public Integer getErrorCode() { return errorCode; }
    public String getErrorMessage() { return errorMessage; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}

package com.lianpayhub.domain.ai;

import com.lianpayhub.domain.BaseEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "ai_chat_request", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ai_chat_request_scope_key", columnNames = {"user_id", "app_id", "idempotency_key"}),
        @UniqueConstraint(name = "uk_ai_chat_request_id", columnNames = "request_id")
})
public class AiChatRequestRecord extends BaseEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id", nullable = false)
    private Long userId;
    @Column(name = "app_id", nullable = false, length = 64)
    private String appId;
    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;
    @Column(name = "request_id", nullable = false, length = 36)
    private String requestId;
    @Column(name = "payload_hash", nullable = false, length = 64)
    private String payloadHash;
    @Column(name = "status", nullable = false, length = 24)
    private String status;
    @Lob @Column(name = "result_json", columnDefinition = "LONGTEXT")
    private String resultJson;
    @Column(name = "error_code")
    private Integer errorCode;
    @Column(name = "error_message", length = 512)
    private String errorMessage;

    protected AiChatRequestRecord() {}
    public AiChatRequestRecord(Long userId, String appId, String key, String requestId, String payloadHash) {
        this.userId = userId; this.appId = appId; this.idempotencyKey = key;
        this.requestId = requestId; this.payloadHash = payloadHash; this.status = "IN_PROGRESS";
    }
    public void succeed(String resultJson) { this.resultJson = resultJson; this.status = "SUCCEEDED"; }
    public void fail(int code, String message, boolean uncertain) {
        this.status = uncertain ? "UNKNOWN" : "FAILED";
        this.errorCode = code; this.errorMessage = message;
    }
    public Long getUserId() { return userId; }
    public String getAppId() { return appId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getRequestId() { return requestId; }
    public String getPayloadHash() { return payloadHash; }
    public String getStatus() { return status; }
    public String getResultJson() { return resultJson; }
    public Integer getErrorCode() { return errorCode; }
    public String getErrorMessage() { return errorMessage; }
}

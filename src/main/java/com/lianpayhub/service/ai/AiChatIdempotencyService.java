package com.lianpayhub.service.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.AiChatRequestRecord;
import com.lianpayhub.repository.AiChatRequestRepository;
import com.lianpayhub.web.api.AiChatRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.codec.Hex;
import org.springframework.stereotype.Service;

@Service
public class AiChatIdempotencyService {
    private final AiChatRequestStore store;
    private final AiChatRequestRepository repository;
    private final AiChatExecutionService execution;
    private final ObjectMapper mapper;

    public AiChatIdempotencyService(AiChatRequestStore store, AiChatRequestRepository repository,
                                    AiChatExecutionService execution, ObjectMapper mapper) {
        this.store = store; this.repository = repository; this.execution = execution; this.mapper = mapper;
    }

    public AiChatResult chat(Long userId, AiChatRequest request, String key) {
        if (key == null || !key.matches("[A-Za-z0-9._:-]{1,128}"))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Idempotency-Key 必须为 1-128 位字母、数字、点、下划线、冒号或横线");
        AiUsageFeatures.validate(request.getFeature());
        String hash = payloadHash(request);
        AiChatRequestRecord record;
        try {
            record = store.reserve(userId, request.appId(), key, hash);
        } catch (DataIntegrityViolationException duplicate) {
            record = repository.findByUserIdAndAppIdAndIdempotencyKey(userId, request.appId(), key)
                    .orElseThrow(() -> new BusinessException(ErrorCode.CONFLICT, "幂等键冲突，请稍后查询"));
            if (!hash.equals(record.getPayloadHash()))
                throw new BusinessException(ErrorCode.CONFLICT, "同一 Idempotency-Key 不能用于不同请求");
            if ("SUCCEEDED".equals(record.getStatus())) return parseResult(record.getResultJson());
            if ("FAILED".equals(record.getStatus())) {
                ErrorCode code = errorCode(record.getErrorCode());
                if (code == ErrorCode.AI_INVALID_JSON_OUTPUT)
                    throw AiChatOutputException.replay(record.getRequestId(), record.getErrorMessage());
                throw new BusinessException(code, record.getErrorMessage());
            }
            throw new BusinessException(ErrorCode.AI_REQUEST_PENDING,
                    "请求已受理，请查询 /api/ai/chat/requests/" + record.getRequestId());
        }
        try {
            return execution.execute(userId, record.getRequestId(), request);
        } catch (BusinessException ex) {
            boolean uncertain = ex.errorCode() != ErrorCode.AI_POINTS_INSUFFICIENT
                    && ex.errorCode() != ErrorCode.AI_MODEL_UNAVAILABLE
                    && ex.errorCode() != ErrorCode.AI_INVALID_JSON_OUTPUT;
            store.fail(userId, request.appId(), record.getRequestId(), ex.errorCode().code(), ex.getMessage(), uncertain);
            throw ex;
        } catch (RuntimeException ex) {
            store.fail(userId, request.appId(), record.getRequestId(), ErrorCode.SERVER_ERROR.code(),
                    "上游结果待确认", true);
            throw ex;
        }
    }

    public AiChatRequestStatus status(Long userId, String appId, String requestId) {
        AiChatRequestRecord record = repository.findByUserIdAndAppIdAndRequestId(userId, appId, requestId)
                .filter(item -> !item.getIdempotencyKey().startsWith("invoke/"))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "AI 请求不存在"));
        return statusOf(record, requestId);
    }

    public AiChatRequestStatus statusByKey(Long userId, String appId, String key) {
        if (key == null || !key.matches("[A-Za-z0-9._:-]{1,128}"))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Idempotency-Key 格式错误");
        AiChatRequestRecord record = repository.findByUserIdAndAppIdAndIdempotencyKey(userId, appId, key)
                .filter(item -> !item.getIdempotencyKey().startsWith("invoke/"))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "AI 请求不存在"));
        return statusOf(record, record.getRequestId());
    }

    private AiChatRequestStatus statusOf(AiChatRequestRecord record, String requestId) {
        return new AiChatRequestStatus(requestId, record.getStatus(),
                "SUCCEEDED".equals(record.getStatus()) ? parseResult(record.getResultJson()) : null,
                record.getErrorCode(), record.getErrorMessage(), record.getCreatedAt());
    }

    private ErrorCode errorCode(Integer code) {
        for (ErrorCode item : ErrorCode.values()) if (item.code() == (code == null ? -1 : code)) return item;
        return ErrorCode.SERVER_ERROR;
    }

    private AiChatResult parseResult(String json) {
        try { return mapper.readValue(json, AiChatResult.class); }
        catch (Exception ex) { throw new BusinessException(ErrorCode.SERVER_ERROR, "已保存的 AI 响应无法解析"); }
    }

    private String payloadHash(AiChatRequest request) {
        try {
            Map<String, Object> payload = new LinkedHashMap<String, Object>();
            payload.put("appId", request.appId()); payload.put("providerCode", request.providerCode());
            payload.put("platformId", request.platformId()); payload.put("model", request.model());
            payload.put("message", request.message()); payload.put("stream", request.stream());
            payload.put("imageUrl", request.imageUrl());
            if (request.getResponseFormat() != null) payload.put("response_format", request.getResponseFormat());
            if (request.getMessages() != null) payload.put("messages", request.getMessages());
            if (request.getMaxCompletionTokens() != null) payload.put("max_completion_tokens", request.getMaxCompletionTokens());
            if (request.getFeature() != null) payload.put("feature", request.getFeature());
            byte[] bytes = MessageDigest.getInstance("SHA-256")
                    .digest(mapper.writeValueAsString(payload).getBytes(StandardCharsets.UTF_8));
            return new String(Hex.encode(bytes));
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.SERVER_ERROR, "AI 请求摘要生成失败");
        }
    }
}

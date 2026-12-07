package com.lianpayhub.service.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.AiChatRequestRecord;
import com.lianpayhub.repository.AiChatRequestRepository;
import com.lianpayhub.web.api.AiEmbeddingRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class AiEmbeddingIdempotencyService {
    private final AiChatRequestStore store;
    private final AiChatRequestRepository records;
    private final AiEmbeddingExecutionService execution;
    private final ObjectMapper mapper;

    public AiEmbeddingIdempotencyService(AiChatRequestStore store, AiChatRequestRepository records,
                                         AiEmbeddingExecutionService execution, ObjectMapper mapper) {
        this.store = store; this.records = records; this.execution = execution; this.mapper = mapper;
    }

    public AiEmbeddingResult embed(Long userId, AiEmbeddingRequest request, String key) {
        validate(request);
        if (key == null || !key.matches("[A-Za-z0-9._:-]{1,117}"))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Idempotency-Key 必须为 1-117 位字母、数字、点、下划线、冒号或横线");
        String scopedKey = "embedding:" + key;
        AiUsageFeatures.validate(request.getFeature());
        String hash = hash(request);
        AiChatRequestRecord record;
        try { record = store.reserve(userId, request.getAppId(), scopedKey, hash); }
        catch (DataIntegrityViolationException duplicate) {
            record = records.findByUserIdAndAppIdAndIdempotencyKey(userId, request.getAppId(), scopedKey)
                    .orElseThrow(() -> new BusinessException(ErrorCode.CONFLICT, "幂等键冲突，请稍后查询"));
            if (!hash.equals(record.getPayloadHash()))
                throw new BusinessException(ErrorCode.CONFLICT, "同一 Idempotency-Key 不能用于不同请求");
            if ("SUCCEEDED".equals(record.getStatus())) return parse(record.getResultJson());
            if ("FAILED".equals(record.getStatus())) throw new BusinessException(
                    errorCode(record.getErrorCode()), record.getErrorMessage());
            throw new BusinessException(ErrorCode.AI_REQUEST_PENDING, "请求已受理，请查询向量请求状态");
        }
        try { return execution.execute(userId, record.getRequestId(), request); }
        catch (BusinessException ex) {
            boolean uncertain = ex.errorCode() != ErrorCode.BAD_REQUEST
                    && ex.errorCode() != ErrorCode.AI_POINTS_INSUFFICIENT
                    && ex.errorCode() != ErrorCode.AI_MODEL_UNAVAILABLE;
            store.fail(userId, request.getAppId(), record.getRequestId(), ex.errorCode().code(), ex.getMessage(), uncertain);
            throw ex;
        } catch (RuntimeException ex) {
            store.fail(userId, request.getAppId(), record.getRequestId(), ErrorCode.SERVER_ERROR.code(),
                    "上游结果待确认", true);
            throw ex;
        }
    }

    public AiEmbeddingRequestStatus status(Long userId, String appId, String key) {
        if (key == null || !key.matches("[A-Za-z0-9._:-]{1,117}"))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Idempotency-Key 格式错误");
        AiChatRequestRecord record = records.findByUserIdAndAppIdAndIdempotencyKey(userId, appId, "embedding:" + key)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "向量请求不存在"));
        return new AiEmbeddingRequestStatus(record.getRequestId(), record.getStatus(),
                "SUCCEEDED".equals(record.getStatus()) ? parse(record.getResultJson()) : null,
                record.getErrorCode(), record.getErrorMessage(), record.getCreatedAt());
    }

    private void validate(AiEmbeddingRequest request) {
        Object input = request.getInput();
        if (input instanceof String) {
            if (((String) input).trim().isEmpty() || ((String) input).length() > 32000)
                throw new BusinessException(ErrorCode.BAD_REQUEST, "input 必须为 1-32000 字符的文本");
        } else if (input instanceof List) {
            List<?> items = (List<?>) input;
            if (items.isEmpty() || items.size() > 128)
                throw new BusinessException(ErrorCode.BAD_REQUEST, "input 数组需包含 1-128 条文本");
            int totalLength = 0;
            for (Object item : items) {
                if (!(item instanceof String) || ((String) item).trim().isEmpty() || ((String) item).length() > 32000)
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "input 数组只能包含非空文本，每条最多 32000 字符");
                totalLength += ((String) item).length();
            }
            if (totalLength > 128000)
                throw new BusinessException(ErrorCode.BAD_REQUEST, "input 数组总长度不能超过 128000 字符");
        } else throw new BusinessException(ErrorCode.BAD_REQUEST, "input 必须是文本或文本数组");
        if (request.getDimensions() != null && (request.getDimensions() < 1 || request.getDimensions() > 3072))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "dimensions 必须介于 1 和 3072 之间");
        if (request.getEncodingFormat() != null && !"float".equals(request.getEncodingFormat())
                && !"base64".equals(request.getEncodingFormat()))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "encoding_format 只支持 float 或 base64");
    }

    private String hash(AiEmbeddingRequest request) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(
                    mapper.writeValueAsString(request).getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte value : bytes) hex.append(String.format("%02x", value & 0xff));
            return hex.toString();
        } catch (Exception ex) { throw new BusinessException(ErrorCode.SERVER_ERROR, "向量请求摘要生成失败"); }
    }

    private AiEmbeddingResult parse(String json) {
        try { return mapper.readValue(json, AiEmbeddingResult.class); }
        catch (Exception ex) { throw new BusinessException(ErrorCode.SERVER_ERROR, "已保存的向量响应无法解析"); }
    }

    private ErrorCode errorCode(Integer code) {
        for (ErrorCode value : ErrorCode.values()) if (value.code() == (code == null ? -1 : code)) return value;
        return ErrorCode.SERVER_ERROR;
    }
}

package com.lianpayhub.service.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.AiChatRequestRecord;
import com.lianpayhub.repository.AiChatRequestRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AiInvokeRequests {
    private final AiChatRequestStore store;
    private final AiChatRequestRepository records;
    private final AiGatewayService gateway;
    private final AiModelSelectionService selection;
    private final ObjectMapper mapper;
    private final TransactionTemplate transaction;
    private final AceDataService aceData;

    public AiInvokeRequests(AiChatRequestStore store, AiChatRequestRepository records, AiGatewayService gateway,
                            AiModelSelectionService selection, ObjectMapper mapper, PlatformTransactionManager manager,
                            AceDataService aceData) {
        this.store = store;
        this.records = records;
        this.gateway = gateway;
        this.selection = selection;
        this.mapper = mapper;
        this.transaction = new TransactionTemplate(manager);
        this.aceData = aceData;
    }

    public Object invoke(Long user, String app, Long platform, String operation, Map<String, Object> parameters,
                         String feature, String key) {
        AiUsageFeatures.validate(feature);
        if (key == null) return gateway.aceData(user, app, resolve(app, platform, operation), operation, parameters, feature);
        String scoped = scopedKey(key);
        String hash = digest(platform, operation, parameters, feature);
        AiChatRequestRecord reservation;
        try {
            reservation = store.reserve(user, app, scoped, hash);
        } catch (DataIntegrityViolationException ex) {
            AiChatRequestRecord previous = find(user, app, scoped);
            if (!hash.equals(previous.getPayloadHash()))
                throw new BusinessException(ErrorCode.CONFLICT, "同一 Idempotency-Key 不能用于不同请求");
            if ("SUCCEEDED".equals(previous.getStatus())) return envelope(previous);
            if ("FAILED".equals(previous.getStatus())) {
                for (ErrorCode code : ErrorCode.values())
                    if (Integer.valueOf(code.code()).equals(previous.getErrorCode()))
                        throw new BusinessException(code, previous.getErrorMessage());
                throw new BusinessException(ErrorCode.SERVER_ERROR);
            }
            throw new BusinessException(ErrorCode.AI_REQUEST_PENDING, "请查询原扩展请求状态");
        }
        String id = reservation.getRequestId();
        try {
            return transaction.execute(status -> {
                Long selected = resolve(app, platform, operation);
                Object result = gateway.aceData(user, app, selected, operation, parameters, feature, id);
                AiChatRequestRecord record = records.findByUserIdAndAppIdAndRequestId(user, app, id)
                        .orElseThrow(() -> new BusinessException(ErrorCode.SERVER_ERROR));
                try { record.succeed(mapper.writeValueAsString(result)); }
                catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
                    throw new BusinessException(ErrorCode.SERVER_ERROR, "扩展调用结果保存失败");
                }
                return envelope(record);
            });
        } catch (BusinessException ex) {
            boolean uncertain = ex.errorCode() != ErrorCode.AI_MODEL_UNAVAILABLE
                    && ex.errorCode() != ErrorCode.AI_POINTS_INSUFFICIENT && ex.errorCode() != ErrorCode.BAD_REQUEST;
            store.fail(user, app, id, ex.errorCode().code(), ex.getMessage(), uncertain);
            throw ex;
        } catch (RuntimeException ex) {
            store.fail(user, app, id, ErrorCode.SERVER_ERROR.code(), "上游结果待确认", true);
            throw ex;
        }
    }

    public Map<String, Object> status(Long user, String app, String key) {
        return envelope(find(user, app, scopedKey(key)));
    }

    private Long resolve(String app, Long platform, String operation) {
        String type = null;
        if (platform == null) {
            if ("image-generation".equals(operation)) type = "image";
            else for (Map<String, Object> item : aceData.operations()) {
                if (!operation.equals(item.get("id"))) continue;
                switch (String.valueOf(item.get("category"))) {
                    case "图片": type = "image"; break;
                    case "视频": type = "video"; break;
                    case "文字与多模态": type = "openai-embeddings".equals(operation) ? "embedding" : "chat"; break;
                    case "音频与音乐":
                        if (operation.startsWith("suno-") || operation.startsWith("producer-")) type = "music";
                        else if ("fish-tts".equals(operation) || "openai-audio-speech".equals(operation)) type = "speech";
                        else type = "audio";
                        break;
                    default: break;
                }
                break;
            }
        }
        return selection.requireSettingForType(app, null, platform, type).getAiProviderConfigId();
    }

    private AiChatRequestRecord find(Long user, String app, String key) {
        return records.findByUserIdAndAppIdAndIdempotencyKey(user, app, key)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "扩展请求不存在"));
    }

    private String scopedKey(String key) {
        if (key == null || !key.matches("[A-Za-z0-9._:-]{1,121}"))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Idempotency-Key 格式错误");
        // Slash is outside the accepted chat and embedding key alphabet.
        return "invoke/" + key;
    }

    private String digest(Long platform, String operation, Map<String, Object> parameters, String feature) {
        try {
            byte[] payload = mapper.writer().with(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                    .writeValueAsBytes(java.util.Arrays.asList(platform, operation, parameters, feature));
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(payload);
            StringBuilder result = new StringBuilder(64);
            for (byte value : digest) result.append(String.format("%02x", value & 0xff));
            return result.toString();
        } catch (java.io.IOException | java.security.NoSuchAlgorithmException ex) {
            throw new BusinessException(ErrorCode.SERVER_ERROR, "扩展请求摘要生成失败");
        }
    }

    private Map<String, Object> envelope(AiChatRequestRecord record) {
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("requestId", record.getRequestId());
        result.put("status", record.getStatus());
        result.put("errorCode", record.getErrorCode());
        result.put("errorMessage", record.getErrorMessage());
        if ("SUCCEEDED".equals(record.getStatus())) {
            try { result.put("result", mapper.readTree(record.getResultJson())); }
            catch (java.io.IOException ex) { throw new BusinessException(ErrorCode.SERVER_ERROR, "扩展结果读取失败"); }
        }
        return result;
    }
}

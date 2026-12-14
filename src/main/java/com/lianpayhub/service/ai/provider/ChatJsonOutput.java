package com.lianpayhub.service.ai.provider;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import java.io.IOException;

final class ChatJsonOutput {
    private ChatJsonOutput() {}

    static void requireObject(ObjectMapper mapper, String content) {
        if (!isObject(mapper, content)) throw new BusinessException(ErrorCode.AI_INVALID_JSON_OUTPUT);
    }

    static boolean isObject(ObjectMapper mapper, String content) {
        if (content == null || content.trim().isEmpty()) return false;
        try {
            JsonNode parsed = mapper.reader()
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                    .readTree(content);
            return parsed != null && parsed.isObject();
        } catch (IOException ignored) {
            // Keep upstream content out of client errors.
            return false;
        }
    }
}

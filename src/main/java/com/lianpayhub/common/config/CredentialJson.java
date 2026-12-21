package com.lianpayhub.common.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import java.util.Iterator;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class CredentialJson {
    private final ObjectMapper mapper;

    public CredentialJson(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public String merge(String existingJson, String patchJson) {
        if (patchJson == null || patchJson.trim().isEmpty()) {
            return existingJson;
        }
        ObjectNode patch = readObject(patchJson);
        if (patch == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "凭据配置须为 JSON 对象");
        }
        ObjectNode merged = readObject(existingJson);
        if (merged == null) {
            merged = mapper.createObjectNode();
        }
        Iterator<Map.Entry<String, JsonNode>> fields = patch.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            JsonNode value = field.getValue();
            if (!value.isNull() && (!value.isTextual() || !value.asText().trim().isEmpty())) {
                merged.set(field.getKey(), value);
            }
        }
        return merged.size() == 0 ? existingJson : merged.toString();
    }

    private ObjectNode readObject(String json) {
        if (json == null || json.trim().isEmpty()) {
            return null;
        }
        try {
            JsonNode node = mapper.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(json);
            return node instanceof ObjectNode ? (ObjectNode) node : null;
        } catch (JsonProcessingException ex) {
            return null;
        }
    }
}

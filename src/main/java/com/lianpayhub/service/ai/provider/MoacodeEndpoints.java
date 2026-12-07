package com.lianpayhub.service.ai.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import java.util.Locale;

public final class MoacodeEndpoints {
    private MoacodeEndpoints() {}

    public static String family(String model) {
        String name = model.toLowerCase(Locale.ROOT);
        if (name.startsWith("claude-")) return "claude";
        if (name.startsWith("gemini-")) return "gemini";
        return "gpt";
    }

    public static String path(JsonNode config, String family) {
        String mode = config.path("upstreamMode").asText("");
        if ("manual".equals(mode)) {
            String value = config.path("upstreamPaths").path(family).asText("").trim();
            String checked = value.replace("{model}", "model");
            boolean hasModel = value.contains("{model}");
            if (!checked.matches("(/[A-Za-z0-9._:-]+)+") || checked.matches(".*/\\.{1,2}(/.*)?")
                    || ("gemini".equals(family) != hasModel))
                throw invalid("请输入有效的 " + family + " 上游路径，Gemini 路径需包含 {model}");
            if ("gpt".equals(family) && !value.endsWith("/responses") && !value.endsWith("/chat/completions"))
                throw invalid("GPT 路径需以 /responses 或 /chat/completions 结尾");
            return value;
        }
        if (!mode.isEmpty() && !"auto".equals(mode)) throw invalid("上游 API 模式请选择自动或手动");
        if ("claude".equals(family)) return "/v1/messages";
        if ("gemini".equals(family)) return "/v1beta/models/{model}:generateContent";
        String legacy = config.path("apiType").asText("responses");
        if (mode.isEmpty() && "chat_completions".equals(legacy)) return "/v1/chat/completions";
        if (mode.isEmpty() && !"responses".equals(legacy)) throw invalid("MoaCode API 类型不支持");
        return "/v1/responses";
    }

    public static String gptApiType(JsonNode config) {
        return path(config, "gpt").endsWith("/chat/completions") ? "chat_completions" : "responses";
    }

    public static void validate(ObjectNode config) {
        for (String family : new String[] {"gpt", "claude", "gemini"}) path(config, family);
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(ErrorCode.BAD_REQUEST, message);
    }
}

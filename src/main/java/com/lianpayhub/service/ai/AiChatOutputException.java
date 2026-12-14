package com.lianpayhub.service.ai;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;

public final class AiChatOutputException extends BusinessException {
    public enum Reason {
        OUTPUT_TRUNCATED("上游达到输出长度上限"),
        EMPTY_CONTENT("上游未返回正文"),
        INVALID_JSON("上游正文不是完整的 JSON 对象"),
        OUTPUT_REFUSED("上游拒绝返回正文"),
        UNEXPECTED_RESPONSE("上游聊天响应格式或结束状态异常");

        private final String description;

        Reason(String description) {
            this.description = description;
        }
    }

    private final Reason reason;
    private final String requestId;

    public AiChatOutputException(Reason reason, String requestId) {
        super(ErrorCode.AI_INVALID_JSON_OUTPUT, message(reason, requestId));
        this.reason = reason;
        this.requestId = requestId;
    }

    public Reason getReason() { return reason; }
    public String getRequestId() { return requestId; }

    static BusinessException replay(String requestId, String storedMessage) {
        for (Reason reason : Reason.values()) {
            if (message(reason, requestId).equals(storedMessage))
                return new AiChatOutputException(reason, requestId);
        }
        return new BusinessException(ErrorCode.AI_INVALID_JSON_OUTPUT, storedMessage);
    }

    private static String message(Reason reason, String requestId) {
        return ErrorCode.AI_INVALID_JSON_OUTPUT.message() + "（" + reason.description + "）"
                + (requestId == null ? "" : "，请求 ID " + requestId);
    }
}

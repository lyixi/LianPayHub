package com.lianpayhub.common.error;

public enum ErrorCode {
    BAD_REQUEST(400, "请求参数不正确"),
    FORBIDDEN(403, "没有权限执行该操作"),
    NOT_FOUND(404, "资源不存在"),
    CONFLICT(409, "资源状态冲突"),
    RATE_LIMITED(429, "请求过于频繁"),
    SESSION_EXPIRED(1401, "会话已失效，请重新登录"),
    AI_POINTS_INSUFFICIENT(1402, "AI 点数不足"),
    AI_MODEL_UNAVAILABLE(1404, "模型不可用"),
    AI_REQUEST_PENDING(1409, "AI 请求处理中或结果待确认"),
    AI_RATE_LIMITED(1429, "AI 请求过于频繁，请稍后重试"),
    AI_INVALID_JSON_OUTPUT(1452, "AI 未返回完整的 JSON 对象"),
    PURCHASE_SESSION_EXPIRED(1501, "商城会话已失效，请从 APP 重新打开"),
    PURCHASE_CHANNEL_UNAVAILABLE(1502, "商城支付渠道或方式未开通"),
    PURCHASE_ORDER_PENDING(1503, "此方案已有待处理订单，请先处理原订单"),
    PURCHASE_LIMIT_REACHED(1504, "已达到购买次数限制"),
    SERVER_ERROR(500, "服务器异常");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int code() {
        return code;
    }

    public String message() {
        return message;
    }
}

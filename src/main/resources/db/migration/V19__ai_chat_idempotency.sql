CREATE TABLE IF NOT EXISTS ai_chat_request (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    app_id VARCHAR(64) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_id VARCHAR(36) NOT NULL,
    payload_hash VARCHAR(64) NOT NULL,
    status VARCHAR(24) NOT NULL,
    result_json LONGTEXT NULL,
    error_code INT NULL,
    error_message VARCHAR(512) NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    UNIQUE KEY uk_ai_chat_request_scope_key (user_id, app_id, idempotency_key),
    UNIQUE KEY uk_ai_chat_request_id (request_id)
);

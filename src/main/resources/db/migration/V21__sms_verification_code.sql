CREATE TABLE IF NOT EXISTS sms_verification_code (
  code_key VARCHAR(128) NOT NULL PRIMARY KEY,
  code_hash VARCHAR(128) NOT NULL,
  nonce VARCHAR(36) NOT NULL,
  expire_at DATETIME NOT NULL,
  last_sent_at DATETIME NOT NULL,
  attempts INT NOT NULL DEFAULT 0,
  KEY idx_sms_verification_expire (expire_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS sms_rate_limit (
  rate_key VARCHAR(128) NOT NULL PRIMARY KEY,
  request_count INT NOT NULL DEFAULT 0,
  expire_at DATETIME NOT NULL,
  KEY idx_sms_rate_limit_expire (expire_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

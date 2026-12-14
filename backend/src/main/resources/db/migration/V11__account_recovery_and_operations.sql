ALTER TABLE app_user ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE app_user ADD COLUMN auth_version INT NOT NULL DEFAULT 0;
CREATE TABLE account_mail_token (
    token_hash CHAR(64) PRIMARY KEY,
    user_id BIGINT NOT NULL,
    purpose VARCHAR(16) NOT NULL,
    target_email VARCHAR(120) NOT NULL,
    auth_version INT NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    used_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE
);
CREATE INDEX idx_mail_token_expiry ON account_mail_token(expires_at);
CREATE INDEX idx_mail_token_account ON account_mail_token(user_id,purpose);
CREATE TABLE request_rate_bucket (
    bucket_key CHAR(64) PRIMARY KEY,
    hits INT NOT NULL DEFAULT 0,
    expires_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_rate_bucket_expiry ON request_rate_bucket(expires_at);
CREATE TABLE operation_audit (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    actor_id BIGINT,
    action_name VARCHAR(64) NOT NULL,
    target_key VARCHAR(300) NOT NULL,
    before_json TEXT NOT NULL,
    after_json TEXT NOT NULL,
    reason VARCHAR(1000) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE user_feedback (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    category VARCHAR(32) NOT NULL,
    content_text VARCHAR(2000) NOT NULL,
    page_path VARCHAR(500) NOT NULL,
    status_text VARCHAR(32) NOT NULL DEFAULT 'OPEN',
    reply_text VARCHAR(1000) NOT NULL DEFAULT '',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE
);
CREATE TABLE source_field_override (
    school_name VARCHAR(100) NOT NULL,
    record_key VARCHAR(64) NOT NULL,
    field_name VARCHAR(100) NOT NULL,
    raw_value TEXT NOT NULL,
    reason VARCHAR(1000) NOT NULL,
    source_url VARCHAR(1200) NOT NULL,
    original_fingerprint CHAR(64) NOT NULL,
    revision INT NOT NULL,
    actor_id BIGINT NOT NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY(school_name,record_key,field_name)
);
CREATE TABLE ai_runtime_control (
    id INT PRIMARY KEY,
    paused BOOLEAN NOT NULL DEFAULT FALSE,
    user_daily_limit INT NULL,
    daily_limit INT NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
INSERT INTO ai_runtime_control(id) VALUES(1);
CREATE TABLE ai_usage_daily (
    usage_day DATE NOT NULL,
    user_id BIGINT NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    successes INT NOT NULL DEFAULT 0,
    failures INT NOT NULL DEFAULT 0,
    input_tokens BIGINT NOT NULL DEFAULT 0,
    output_tokens BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY(usage_day,user_id)
);

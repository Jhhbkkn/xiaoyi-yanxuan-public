-- Single-session JWT revocation (new tokens with jti) and persistent email send attempt guards.
CREATE TABLE revoked_jwt_token (
    jti VARCHAR(64) PRIMARY KEY,
    user_id BIGINT NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    revoked_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE
);
CREATE INDEX idx_revoked_jwt_expiry ON revoked_jwt_token(expires_at);

CREATE TABLE account_email_send_attempt (
    user_id BIGINT NOT NULL,
    purpose VARCHAR(16) NOT NULL,
    attempt_id VARCHAR(64) NOT NULL,
    target_email VARCHAR(120) NOT NULL,
    auth_version INT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, purpose),
    FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE
);
CREATE INDEX idx_email_send_attempt_created ON account_email_send_attempt(created_at);

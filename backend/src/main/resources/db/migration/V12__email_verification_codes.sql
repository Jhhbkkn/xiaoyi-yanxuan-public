CREATE TABLE account_email_code (
    user_id BIGINT NOT NULL,
    purpose VARCHAR(16) NOT NULL,
    target_email VARCHAR(120) NOT NULL,
    challenge_id CHAR(43) NOT NULL UNIQUE,
    code_hash CHAR(64) NOT NULL,
    auth_version INT NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    expires_at TIMESTAMP NOT NULL,
    used_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY(user_id, purpose),
    FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE
);
CREATE INDEX idx_email_code_expiry ON account_email_code(expires_at);
-- Link-based verification is retired. Keep the table for migration history and cleanup.
UPDATE account_mail_token SET used_at=CURRENT_TIMESTAMP WHERE used_at IS NULL;

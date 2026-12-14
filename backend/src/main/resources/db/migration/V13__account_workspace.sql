-- Account workspace: current comparison, named comparison/selection schemes and browsing history.
-- Store only user choices and stable references; never copy school or major data.
CREATE TABLE user_workspace_state (
    user_id BIGINT NOT NULL,
    comparison_current_json TEXT NOT NULL,
    comparison_revision INT NOT NULL DEFAULT 0,
    history_cleared_at TIMESTAMP(3) NULL,
    updated_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (user_id),
    FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE
);

CREATE TABLE user_comparison_scheme (
    user_id BIGINT NOT NULL,
    client_key VARCHAR(64) NOT NULL,
    title VARCHAR(60) NOT NULL,
    entries_json TEXT NOT NULL,
    revision INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted_at TIMESTAMP(3) NULL,
    PRIMARY KEY (user_id, client_key),
    FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE
);
CREATE INDEX idx_comparison_scheme_user_created ON user_comparison_scheme(user_id, created_at);

CREATE TABLE user_selection_scheme (
    user_id BIGINT NOT NULL,
    client_key VARCHAR(64) NOT NULL,
    title VARCHAR(60) NOT NULL,
    form_json TEXT NOT NULL,
    candidate_count INT NOT NULL DEFAULT 0,
    revision INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted_at TIMESTAMP(3) NULL,
    PRIMARY KEY (user_id, client_key),
    FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE
);
CREATE INDEX idx_selection_scheme_user_created ON user_selection_scheme(user_id, created_at);

CREATE TABLE user_browsing_history (
    user_id BIGINT NOT NULL,
    item_key VARCHAR(160) NOT NULL,
    school_name VARCHAR(100) NOT NULL,
    record_key VARCHAR(64) NOT NULL DEFAULT '',
    major_name VARCHAR(300) NULL,
    viewed_at TIMESTAMP(3) NOT NULL,
    PRIMARY KEY (user_id, item_key),
    FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE
);
CREATE INDEX idx_browsing_history_user_viewed ON user_browsing_history(user_id, viewed_at);

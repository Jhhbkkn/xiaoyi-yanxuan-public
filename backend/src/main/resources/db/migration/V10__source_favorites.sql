-- Keep references through incremental imports, which delete/reinsert source snapshots.
-- No source FK or entity copies; user removal cascades only that user's favorites.
CREATE TABLE user_school_favorite (
    user_id BIGINT NOT NULL,
    school_name VARCHAR(100) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, school_name),
    FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE
);
CREATE TABLE user_major_favorite (
    user_id BIGINT NOT NULL,
    school_name VARCHAR(100) NOT NULL,
    record_key VARCHAR(64) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, school_name, record_key),
    FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE
);

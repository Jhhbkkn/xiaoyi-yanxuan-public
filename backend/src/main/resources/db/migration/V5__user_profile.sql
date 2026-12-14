CREATE TABLE user_profile (
    user_id BIGINT PRIMARY KEY,
    nickname VARCHAR(30) NOT NULL DEFAULT '',
    motto VARCHAR(80) NOT NULL DEFAULT '',
    gender VARCHAR(16) NOT NULL DEFAULT '',
    birth_year INT,
    avatar_key VARCHAR(32) NOT NULL DEFAULT 'auto',
    fallback_avatar_key VARCHAR(32) NOT NULL,
    school VARCHAR(100) NOT NULL DEFAULT '',
    major VARCHAR(100) NOT NULL DEFAULT '',
    identity VARCHAR(32) NOT NULL DEFAULT '',
    degree VARCHAR(32) NOT NULL DEFAULT '',
    education_type VARCHAR(32) NOT NULL DEFAULT '',
    grade VARCHAR(32) NOT NULL DEFAULT '',
    graduation_year INT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_profile_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE
);

CREATE TABLE user_exam_goal (
    user_id BIGINT PRIMARY KEY,
    exam_year VARCHAR(16) NOT NULL DEFAULT '',
    apply_type VARCHAR(32) NOT NULL DEFAULT '',
    study_mode VARCHAR(32) NOT NULL DEFAULT '',
    target_major VARCHAR(100) NOT NULL DEFAULT '',
    target_region VARCHAR(100) NOT NULL DEFAULT '',
    target_school VARCHAR(100) NOT NULL DEFAULT '',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_exam_goal_profile FOREIGN KEY (user_id) REFERENCES user_profile(user_id) ON DELETE CASCADE
);

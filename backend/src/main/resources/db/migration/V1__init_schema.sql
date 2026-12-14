CREATE TABLE role (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(32) NOT NULL UNIQUE,
    name VARCHAR(64) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE app_user (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    email VARCHAR(120) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    display_name VARCHAR(80),
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE user_role (
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_user_role_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_user_role_role FOREIGN KEY (role_id) REFERENCES role(id) ON DELETE RESTRICT
);

CREATE TABLE university (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(32) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL UNIQUE,
    aliases VARCHAR(255),
    province VARCHAR(50) NOT NULL,
    city VARCHAR(50) NOT NULL,
    official_site VARCHAR(500),
    graduate_admissions_site VARCHAR(500),
    is_985 BOOLEAN NOT NULL DEFAULT TRUE,
    data_status VARCHAR(32) NOT NULL DEFAULT 'BASIC_ONLY',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_university_province ON university(province);

CREATE TABLE college (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    university_id BIGINT NOT NULL,
    name VARCHAR(160) NOT NULL,
    code VARCHAR(32),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_college_university_name UNIQUE (university_id, name),
    CONSTRAINT fk_college_university FOREIGN KEY (university_id) REFERENCES university(id) ON DELETE CASCADE
);

CREATE TABLE source_document (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    source_key VARCHAR(32) NOT NULL UNIQUE,
    university_id BIGINT,
    publisher VARCHAR(200),
    publish_year VARCHAR(20),
    source_type VARCHAR(80),
    title VARCHAR(500) NOT NULL,
    url VARCHAR(1200) NOT NULL,
    access_status VARCHAR(32) NOT NULL DEFAULT 'ACCESSIBLE',
    verification_status VARCHAR(32) NOT NULL DEFAULT 'VERIFIED',
    notes TEXT,
    checked_at DATE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_source_university FOREIGN KEY (university_id) REFERENCES university(id) ON DELETE SET NULL
);

CREATE INDEX idx_source_university_year ON source_document(university_id, publish_year);

CREATE TABLE admission_offering (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    record_key VARCHAR(32) NOT NULL UNIQUE,
    university_id BIGINT NOT NULL,
    college_id BIGINT,
    admission_year INT NOT NULL,
    major_code VARCHAR(32),
    major_name VARCHAR(200) NOT NULL,
    code_level VARCHAR(32),
    degree_type VARCHAR(32),
    study_mode VARCHAR(32),
    campus VARCHAR(100),
    direction_name VARCHAR(500),
    admission_method VARCHAR(80),
    special_type VARCHAR(80),
    total_plan INT,
    recommended_plan INT,
    unified_plan_or_difference INT,
    plan_basis VARCHAR(255),
    subject_scope_status VARCHAR(32) NOT NULL DEFAULT 'UNKNOWN',
    verification_status VARCHAR(32) NOT NULL DEFAULT 'VERIFIED',
    source_key VARCHAR(32),
    source_url VARCHAR(1200),
    notes TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_offering_university FOREIGN KEY (university_id) REFERENCES university(id) ON DELETE CASCADE,
    CONSTRAINT fk_offering_college FOREIGN KEY (college_id) REFERENCES college(id) ON DELETE SET NULL
);

CREATE INDEX idx_offering_query ON admission_offering(university_id, admission_year, major_code);
CREATE INDEX idx_offering_degree_study ON admission_offering(degree_type, study_mode);

CREATE TABLE offering_subject (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    offering_id BIGINT NOT NULL,
    subject_order INT NOT NULL,
    subject_code VARCHAR(32),
    subject_name VARCHAR(200),
    applicability VARCHAR(32) NOT NULL DEFAULT 'UNKNOWN',
    CONSTRAINT uk_offering_subject_order UNIQUE (offering_id, subject_order),
    CONSTRAINT fk_subject_offering FOREIGN KEY (offering_id) REFERENCES admission_offering(id) ON DELETE CASCADE
);

CREATE TABLE admission_annual_record (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    record_key VARCHAR(32) NOT NULL UNIQUE,
    university_id BIGINT NOT NULL,
    college_name VARCHAR(200),
    admission_year INT NOT NULL,
    major_code VARCHAR(32),
    major_name VARCHAR(300),
    scope_level VARCHAR(50),
    total_cutoff DECIMAL(8,2),
    politics_cutoff DECIMAL(8,2),
    english_cutoff DECIMAL(8,2),
    business_one_cutoff DECIMAL(8,2),
    business_two_cutoff DECIMAL(8,2),
    retest_entrants INT,
    retest_mean DECIMAL(8,2),
    admit_count INT,
    admit_mean DECIMAL(8,2),
    admit_min DECIMAL(8,2),
    admit_max DECIMAL(8,2),
    plan_count INT,
    special_count INT,
    retest_admit_ratio DECIMAL(10,4),
    entry_scores_json TEXT,
    source_key VARCHAR(32),
    source_url VARCHAR(1200),
    notes TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_annual_university FOREIGN KEY (university_id) REFERENCES university(id) ON DELETE CASCADE
);

CREATE INDEX idx_annual_query ON admission_annual_record(university_id, admission_year, major_code);

CREATE TABLE favorite (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    offering_id BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_favorite_user_offering UNIQUE (user_id, offering_id),
    CONSTRAINT fk_favorite_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_favorite_offering FOREIGN KEY (offering_id) REFERENCES admission_offering(id) ON DELETE CASCADE
);

INSERT INTO role (code, name) VALUES ('USER', '普通用户');
INSERT INTO role (code, name) VALUES ('ADMIN', '管理员');

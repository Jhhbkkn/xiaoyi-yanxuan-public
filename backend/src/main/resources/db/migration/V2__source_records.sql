-- 原始招生资料层：同时保留字段原文、数值与共享口径，不覆盖现有业务表。
CREATE TABLE source_school_record (
    school_name VARCHAR(100) PRIMARY KEY,
    original_json LONGTEXT NOT NULL
);
CREATE TABLE source_college_record (
    school_name VARCHAR(100) NOT NULL,
    college_name VARCHAR(200) NOT NULL,
    PRIMARY KEY (school_name, college_name),
    FOREIGN KEY (school_name) REFERENCES source_school_record(school_name)
);
CREATE TABLE source_major_record (
    record_key VARCHAR(64) PRIMARY KEY,
    school_name VARCHAR(100) NOT NULL,
    college_name VARCHAR(200) NOT NULL,
    major_code VARCHAR(32),
    major_name VARCHAR(300) NOT NULL,
    public_subject VARCHAR(200),
    subject_json TEXT,
    FOREIGN KEY (school_name, college_name) REFERENCES source_college_record(school_name, college_name)
);
CREATE TABLE source_shared_record (
    school_name VARCHAR(100) NOT NULL,
    shared_key VARCHAR(100) NOT NULL,
    field_name VARCHAR(100) NOT NULL,
    raw_value TEXT,
    scope_description TEXT,
    PRIMARY KEY (school_name, shared_key),
    FOREIGN KEY (school_name) REFERENCES source_school_record(school_name)
);
CREATE TABLE source_major_field (
    record_key VARCHAR(64) NOT NULL,
    field_name VARCHAR(100) NOT NULL,
    raw_value TEXT,
    numeric_value DECIMAL(18,4),
    status_text VARCHAR(100),
    shared_school VARCHAR(100),
    shared_key VARCHAR(100),
    detail_json TEXT NOT NULL,
    PRIMARY KEY (record_key, field_name),
    FOREIGN KEY (record_key) REFERENCES source_major_record(record_key),
    FOREIGN KEY (shared_school, shared_key) REFERENCES source_shared_record(school_name, shared_key)
);

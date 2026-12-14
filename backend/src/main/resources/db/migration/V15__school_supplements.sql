-- Additive evidence tables; existing source snapshots and account references stay intact.
CREATE TABLE source_annual_supplement (
    school_name VARCHAR(100) NOT NULL,
    record_key VARCHAR(64) NOT NULL,
    admission_year INT NOT NULL,
    direction_key VARCHAR(64) NOT NULL DEFAULT '',
    detail_json LONGTEXT NOT NULL,
    PRIMARY KEY (school_name, record_key, admission_year, direction_key),
    FOREIGN KEY (school_name) REFERENCES source_school_record(school_name),
    FOREIGN KEY (record_key) REFERENCES source_major_record(record_key)
);
CREATE TABLE source_retest_supplement (
    school_name VARCHAR(100) NOT NULL,
    college_name VARCHAR(200) NOT NULL,
    rule_year INT NOT NULL,
    detail_json LONGTEXT NOT NULL,
    PRIMARY KEY (school_name, college_name, rule_year),
    FOREIGN KEY (school_name, college_name) REFERENCES source_college_record(school_name, college_name)
);
CREATE TABLE source_finance_supplement (
    school_name VARCHAR(100) NOT NULL,
    policy_key VARCHAR(64) NOT NULL,
    policy_year INT,
    detail_json LONGTEXT NOT NULL,
    PRIMARY KEY (school_name, policy_key),
    FOREIGN KEY (school_name) REFERENCES source_school_record(school_name)
);

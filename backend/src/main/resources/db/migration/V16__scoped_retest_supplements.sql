-- Handbook rules can apply to a school, an institute, a major, or a candidate group.
CREATE TABLE source_scoped_retest_supplement (
    school_name VARCHAR(100) NOT NULL,
    rule_key VARCHAR(64) NOT NULL,
    college_name VARCHAR(200),
    rule_year INT,
    detail_json LONGTEXT NOT NULL,
    PRIMARY KEY (school_name, rule_key),
    FOREIGN KEY (school_name) REFERENCES source_school_record(school_name),
    FOREIGN KEY (school_name, college_name) REFERENCES source_college_record(school_name, college_name)
);

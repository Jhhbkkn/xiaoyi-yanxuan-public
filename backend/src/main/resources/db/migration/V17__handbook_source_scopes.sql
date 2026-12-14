-- Preserve chapter evidence and statistics which cannot be assigned to one catalog major.
-- A scope record is never joined to a major by name or copied into each child major.
CREATE TABLE source_handbook_chapter (
    school_name VARCHAR(100) NOT NULL,
    source_sha256 CHAR(64) NOT NULL,
    detail_json LONGTEXT NOT NULL,
    PRIMARY KEY (school_name, source_sha256),
    FOREIGN KEY (school_name) REFERENCES source_school_record(school_name)
);
CREATE TABLE source_scoped_admission_supplement (
    school_name VARCHAR(100) NOT NULL,
    scope_key VARCHAR(64) NOT NULL,
    admission_year INT,
    detail_json LONGTEXT NOT NULL,
    PRIMARY KEY (school_name, scope_key),
    FOREIGN KEY (school_name) REFERENCES source_school_record(school_name)
);

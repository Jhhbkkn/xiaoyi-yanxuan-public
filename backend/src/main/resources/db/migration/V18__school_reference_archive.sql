CREATE TABLE IF NOT EXISTS school_reference_archive (
    document_path VARCHAR(250) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    media_type VARCHAR(64) NOT NULL,
    content LONGTEXT CHARACTER SET utf8mb4 NOT NULL,
    content_sha256 CHAR(64) NOT NULL,
    PRIMARY KEY (document_path)
) ENGINE=InnoDB;

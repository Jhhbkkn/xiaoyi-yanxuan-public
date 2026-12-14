ALTER TABLE source_school_record ADD COLUMN province VARCHAR(50);
ALTER TABLE source_school_record ADD COLUMN city VARCHAR(50);
ALTER TABLE source_school_record ADD COLUMN is_985 BOOLEAN NOT NULL DEFAULT FALSE;
CREATE INDEX idx_source_school_province ON source_school_record(province);

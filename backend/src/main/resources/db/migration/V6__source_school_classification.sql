ALTER TABLE source_school_record ADD COLUMN is_211 BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE source_school_record SET is_211 = TRUE WHERE is_985 = TRUE;
ALTER TABLE source_college_record ADD COLUMN campus VARCHAR(100);

-- 双非与双一流分别标记；第二轮名单包含全部现有985、211院校。
ALTER TABLE source_school_record ADD COLUMN is_double_first_class BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE source_school_record SET is_double_first_class = TRUE WHERE is_985 = TRUE OR is_211 = TRUE;

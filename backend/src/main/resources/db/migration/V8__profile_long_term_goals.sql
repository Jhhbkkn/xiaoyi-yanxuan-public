-- Keep existing graduation years; no inference from grades.
UPDATE user_profile SET identity = CASE
    WHEN identity = '应届毕业生' AND grade = '已毕业' THEN '已毕业'
    WHEN identity = '应届毕业生' THEN '在校生'
    WHEN identity = '往届生' THEN '已毕业'
    WHEN identity = '在职备考' THEN '在职'
    WHEN identity = '其他' THEN ''
    ELSE identity END;
UPDATE user_profile SET education_type = CASE
    WHEN degree <> '本科' THEN ''
    WHEN education_type = '成人本科' THEN '成人教育本科'
    WHEN education_type = '开放大学' THEN '其他'
    ELSE education_type END;
ALTER TABLE user_profile DROP COLUMN grade;
-- Lists are written as JSON; existing single values remain readable until next save.
ALTER TABLE user_exam_goal MODIFY COLUMN target_major TEXT NOT NULL;
ALTER TABLE user_exam_goal MODIFY COLUMN target_region TEXT NOT NULL;
ALTER TABLE user_exam_goal MODIFY COLUMN target_school TEXT NOT NULL;
UPDATE user_exam_goal SET apply_type = CASE
    WHEN apply_type = '学术型硕士' THEN '学硕'
    WHEN apply_type = '专业型硕士' THEN '专硕'
    WHEN apply_type = '暂未确定' THEN '' ELSE apply_type END;
UPDATE user_exam_goal SET study_mode = '' WHERE study_mode = '暂未确定';

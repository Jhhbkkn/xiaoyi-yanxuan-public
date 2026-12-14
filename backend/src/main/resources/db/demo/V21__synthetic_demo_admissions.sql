-- Fully synthetic fixtures, loaded only with the demo profile.
INSERT INTO source_school_record (school_name, original_json, province, city) VALUES
    ('星湾理工学院（演示）', '{}', '江苏', '南京'),
    ('云桥科技学院（演示）', '{}', '浙江', '杭州');

INSERT INTO source_college_record (school_name, college_name, campus) VALUES
    ('星湾理工学院（演示）', '计算机学院', '星湾校区'),
    ('云桥科技学院（演示）', '信息工程学院', '云桥校区');

INSERT INTO source_major_record (record_key, school_name, college_name, major_code, major_name, public_subject, subject_json) VALUES
    ('DEMO-XW-01', '星湾理工学院（演示）', '计算机学院', '085404', '计算机技术', '政治、英语二、数学二', '{"代码":"408","名称":"计算机学科专业基础","依据":"合成演示数据","标注年份":2026}'),
    ('DEMO-YQ-01', '云桥科技学院（演示）', '信息工程学院', '085404', '计算机技术', '政治、英语二、数学二', '{"代码":"408","名称":"计算机学科专业基础","依据":"合成演示数据","标注年份":2026}');

INSERT INTO source_major_field (record_key, field_name, raw_value, numeric_value, detail_json) VALUES
    ('DEMO-XW-01', '24复试线', '302', 302, '{}'),
    ('DEMO-XW-01', '25复试线', '311', 311, '{}'),
    ('DEMO-XW-01', '25复试人数', '32', 32, '{}'),
    ('DEMO-XW-01', '25录取人数', '24', 24, '{}'),
    ('DEMO-XW-01', '26拟招生人数', '26', 26, '{}'),
    ('DEMO-YQ-01', '24复试线', '298', 298, '{}'),
    ('DEMO-YQ-01', '25复试线', '305', 305, '{}'),
    ('DEMO-YQ-01', '25复试人数', '45', 45, '{}'),
    ('DEMO-YQ-01', '25录取人数', '34', 34, '{}'),
    ('DEMO-YQ-01', '26拟招生人数', '36', 36, '{}');

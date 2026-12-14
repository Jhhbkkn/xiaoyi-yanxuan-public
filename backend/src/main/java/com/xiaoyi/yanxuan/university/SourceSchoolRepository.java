package com.xiaoyi.yanxuan.university;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Shared reader for original school, college and professional records. */
@Repository
@Transactional(readOnly = true)
public class SourceSchoolRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final SourceCorrectionService corrections;
    public SourceSchoolRepository(JdbcTemplate jdbc, ObjectMapper mapper, SourceCorrectionService corrections) { this.jdbc=jdbc; this.mapper=mapper; this.corrections=corrections; }
    record Field(String raw, String shared, String status, JsonNode detail) {}
    record CrossField(List<String> fields, String raw, String description) {}
    record Major(String id, String code, String codeRaw, String name, String publicSubject, String subject, String subjectName,
                 String subjectBasis, Integer subjectYear, boolean subjectPending,
                 List<CrossField> crossFields, Map<String, Field> fields) {}
    record College(String name, String campus, List<Major> majors) {}
    record School(String name, String province, String city, boolean is985, boolean is211, boolean isDoubleFirstClass,
                  List<String> firstClassSubjects, List<String> reviewNotes, List<College> colleges) {}
    public List<School> readSchools(String schoolName) {
        String filter = schoolName == null ? "" : " WHERE school_name = ?";
        Object[] args = schoolName == null ? new Object[0] : new Object[]{schoolName};
        Map<String, School> schools = new LinkedHashMap<>();
        Map<String, College> colleges = new LinkedHashMap<>();
        Map<String, Major> majors = new LinkedHashMap<>();
        Map<String, List<CrossField>> crossFields = new LinkedHashMap<>();
        Map<String, JsonNode> originalMajors = new LinkedHashMap<>();
        jdbc.query("SELECT school_name, is_985, is_211, original_json, province, city, is_double_first_class FROM source_school_record" + filter + " ORDER BY school_name", rs -> {
            String name = rs.getString(1);
            JsonNode original = readJson(rs.getString(4));
            List<String> reviewNotes = new ArrayList<>();
            original.path("待核对").forEach(note -> reviewNotes.add(note.asText()));
            List<String> firstClassSubjects = new ArrayList<>();
            original.path("双一流核查").path("建设学科").forEach(subject -> firstClassSubjects.add(subject.asText()));
            for (JsonNode college : original.path("学校").path("学院")) {
                for (JsonNode major : college.path("专业")) {
                    String key = major.path("记录ID").asText();
                    originalMajors.put(key, major);
                    List<CrossField> spans = new ArrayList<>();
                    for (JsonNode span : major.path("截图跨列原文")) {
                        List<String> labels = new ArrayList<>();
                        span.path("字段").forEach(label -> labels.add(label.asText()));
                        spans.add(new CrossField(labels, text(span, "原文"), null));
                    }
                    for (JsonNode span : original.path("原图跨列合并区域")) {
                        boolean applies = false;
                        for (JsonNode record : span.path("适用记录ID")) if (key.equals(record.asText())) applies = true;
                        if (applies) {
                            List<String> labels = new ArrayList<>();
                            span.path("字段").forEach(label -> labels.add(label.asText()));
                            spans.add(new CrossField(labels, text(span, "原文"), text(span, "说明")));
                        }
                    }
                    crossFields.put(key, spans);
                }
            }
            schools.put(name, new School(name, rs.getString(5), rs.getString(6), rs.getBoolean(2), rs.getBoolean(3),
                    rs.getBoolean(7), firstClassSubjects, reviewNotes, new ArrayList<>()));
        }, args);
        if (schools.isEmpty()) return List.of();
        jdbc.query("SELECT school_name, college_name, campus FROM source_college_record" + filter + " ORDER BY school_name, college_name", rs -> {
            String school = rs.getString(1), name = rs.getString(2);
            College college = new College(name, rs.getString(3), new ArrayList<>());
            colleges.put(school + "\u0000" + name, college); schools.get(school).colleges().add(college);
        }, args);
        jdbc.query("SELECT record_key, school_name, college_name, major_code, major_name, public_subject, subject_json FROM source_major_record" + filter + " ORDER BY record_key", rs -> {
            JsonNode subject = readJson(rs.getString(7));
            JsonNode original = originalMajors.get(rs.getString(1));
            Major major = new Major(rs.getString(1), rs.getString(4), text(original, "专业代码原文"), rs.getString(5), rs.getString(6),
                    text(subject, "代码"), text(subject, "名称原文"), text(subject, "依据"),
                    subject.path("标注年份").isInt() ? subject.path("标注年份").asInt() : null, subject.path("待核对").asBoolean(false),
                    crossFields.getOrDefault(rs.getString(1), List.of()), new LinkedHashMap<>());
            majors.put(major.id(), major);
            colleges.get(rs.getString(2) + "\u0000" + rs.getString(3)).majors().add(major);
        }, args);
        jdbc.query("SELECT f.record_key, f.field_name, f.raw_value, s.raw_value, s.scope_description, f.status_text, f.detail_json FROM source_major_field f JOIN source_major_record m ON f.record_key=m.record_key LEFT JOIN source_shared_record s ON f.shared_school=s.school_name AND f.shared_key=s.shared_key" +
                (schoolName == null ? "" : " WHERE m.school_name = ?") + " ORDER BY f.record_key, f.field_name", rs -> {
            String raw = rs.getString(3); if (raw == null) raw = rs.getString(4);
            Major major = majors.get(rs.getString(1));
            if (major != null) major.fields().put(rs.getString(2), new Field(raw, rs.getString(5), rs.getString(6), readJson(rs.getString(7))));
        }, args);
        corrections.apply(schoolName, majors);
        return new ArrayList<>(schools.values());
    }
    String effectiveHash(String name,String original) {return corrections.effectiveHash(name,original);}
    private JsonNode readJson(String value) {
        if (value == null) return mapper.createObjectNode();
        try {
            JsonNode node = mapper.readTree(value);
            return node == null ? mapper.createObjectNode() : node;
        } catch (Exception e) {
            throw new IllegalStateException("院校资料格式错误", e);
        }
    }
    private static String text(JsonNode node, String key) {
        return node == null || node.path(key).isMissingNode() || node.path(key).isNull() ? null : node.path(key).asText();
    }
}

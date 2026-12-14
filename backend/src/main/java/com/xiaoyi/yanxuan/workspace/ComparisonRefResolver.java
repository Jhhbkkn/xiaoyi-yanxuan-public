package com.xiaoyi.yanxuan.workspace;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.xiaoyi.yanxuan.config.WorkspaceProperties;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lightweight source-record resolver for comparison entries. It deliberately does not use the
 * global availability years: every major receives its own latest data/plan year from its own
 * fields. Missing years stay null and are never filled from another major.
 */
@Service
@Transactional(readOnly = true)
public class ComparisonRefResolver {
    private static final Pattern YEAR_FIELD = Pattern.compile("^(\\d{2})(.+)$");
    private static final List<String> DATA_LABELS = List.of("复试线", "复试人数", "录取人数", "复录比", "拟录取均分", "进复单科及总分均分");
    private static final String PLAN_LABEL = "拟招生人数";

    private final JdbcTemplate jdbc;
    private final WorkspaceProperties properties;

    public ComparisonRefResolver(JdbcTemplate jdbc, WorkspaceProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
    }

    public record Canonical(String recordId, String school, String college, String campus,
                            Integer dataYear, Integer planYear) {}

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Difference(String field, Object submitted, Object current, String reason) {}

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Validation(int position, ComparisonRef original, String status,
                             ComparisonRef current, List<Difference> differences) {}

    /** Returns one validation per input ref, preserving input order. */
    public List<Validation> validate(List<ComparisonRef> refs) {
        if (refs == null || refs.isEmpty()) return List.of();
        List<String> ids = refs.stream()
                .filter(Objects::nonNull)
                .map(ComparisonRef::majorId)
                .filter(Objects::nonNull)
                .filter(id -> !id.isBlank())
                .distinct()
                .toList();
        Map<String, Canonical> canonical = resolve(ids);
        List<Validation> result = new ArrayList<>();
        for (int index = 0; index < refs.size(); index++) {
            ComparisonRef ref = refs.get(index);
            if (ref == null) {
                result.add(new Validation(index, null, "INVALID", null,
                        List.of(new Difference("ref", null, null, "EMPTY_REF"))));
                continue;
            }
            String shape = shapeProblem(ref);
            if (shape != null) {
                result.add(new Validation(index, ref, "INVALID", null,
                        List.of(new Difference("ref", null, null, shape))));
                continue;
            }
            Canonical actual = canonical.get(ref.majorId());
            if (actual == null) {
                result.add(new Validation(index, ref, "MISSING", null,
                        List.of(new Difference("majorId", ref.majorId(), null, "RECORD_NOT_FOUND"))));
                continue;
            }
            List<Difference> differences = new ArrayList<>();
            if (!Objects.equals(ref.school(), actual.school()))
                differences.add(new Difference("school", ref.school(), actual.school(), "SCHOOL_MISMATCH"));
            if (!Objects.equals(ref.college(), actual.college()))
                differences.add(new Difference("college", ref.college(), actual.college(), "COLLEGE_MISMATCH"));
            if (!ref.normalizedCampus().equals(actual.campus() == null ? "" : actual.campus()))
                differences.add(new Difference("campus", ref.normalizedCampus(),
                        actual.campus() == null ? "" : actual.campus(), "CAMPUS_MISMATCH"));
            yearDifference("dataYear", ref.dataYear(), actual.dataYear(), differences);
            yearDifference("planYear", ref.planYear(), actual.planYear(), differences);
            ComparisonRef current = new ComparisonRef(actual.school(), actual.college(), actual.campus(),
                    actual.recordId(), actual.dataYear(), actual.planYear());
            result.add(new Validation(index, ref, differences.isEmpty() ? "OK" : "STALE", current,
                    List.copyOf(differences)));
        }
        return result;
    }

    public Map<String, Canonical> resolve(List<String> recordIds) {
        if (recordIds == null || recordIds.isEmpty()) return Map.of();
        String placeholders = String.join(",",
                java.util.Collections.nCopies(recordIds.size(), "?"));
        Map<String, Canonical> identities = new LinkedHashMap<>();
        jdbc.query("""
                SELECT m.record_key, m.school_name, m.college_name, COALESCE(c.campus,'') campus
                FROM source_major_record m
                JOIN source_college_record c
                  ON c.school_name=m.school_name AND c.college_name=m.college_name
                WHERE m.record_key IN (""" + placeholders + ")",
                rs -> {
                    identities.put(rs.getString(1), new Canonical(rs.getString(1), rs.getString(2),
                            rs.getString(3), rs.getString(4), null, null));
                }, recordIds.toArray());

        Map<String, List<String>> fields = new LinkedHashMap<>();
        jdbc.query("SELECT record_key, field_name FROM source_major_field WHERE record_key IN (" + placeholders + ")",
                rs -> {
                    fields.computeIfAbsent(rs.getString(1), key -> new ArrayList<>()).add(rs.getString(2));
                }, recordIds.toArray());

        Map<String, Canonical> result = new LinkedHashMap<>();
        for (Map.Entry<String, Canonical> entry : identities.entrySet()) {
            Canonical identity = entry.getValue();
            Integer dataYear = null;
            Integer planYear = null;
            for (String field : fields.getOrDefault(entry.getKey(), List.of())) {
                Matcher matcher = YEAR_FIELD.matcher(field);
                if (!matcher.matches()) continue;
                int year;
                try {
                    year = 2000 + Integer.parseInt(matcher.group(1));
                } catch (NumberFormatException ignored) {
                    continue;
                }
                if (year < properties.minDataYear()) continue;
                String label = matcher.group(2);
                if (DATA_LABELS.contains(label)) dataYear = dataYear == null ? year : Math.max(dataYear, year);
                if (PLAN_LABEL.equals(label)) planYear = planYear == null ? year : Math.max(planYear, year);
            }
            result.put(entry.getKey(), new Canonical(identity.recordId(), identity.school(), identity.college(),
                    identity.campus(), dataYear, planYear));
        }
        return result;
    }

    public static boolean hasDifferences(List<Validation> validations) {
        return validations != null && validations.stream().anyMatch(value -> !"OK".equals(value.status()));
    }

    public static List<Validation> differences(List<Validation> validations) {
        return validations == null ? List.of()
                : validations.stream().filter(value -> !"OK".equals(value.status())).toList();
    }

    private static void yearDifference(String field, Integer submitted, Integer current, List<Difference> differences) {
        if (Objects.equals(submitted, current)) return;
        if (submitted == null) {
            differences.add(new Difference(field, null, current, "YEAR_NULL_NOT_ALLOWED"));
        } else if (current == null) {
            differences.add(new Difference(field, submitted, null, "YEAR_NOT_RECORDED"));
        } else {
            differences.add(new Difference(field, submitted, current, "YEAR_MISMATCH"));
        }
    }

    private static String shapeProblem(ComparisonRef ref) {
        if (ref.school() == null || ref.school().isBlank() || ref.school().length() > 300) return "INVALID_SCHOOL";
        if (ref.college() == null || ref.college().isBlank() || ref.college().length() > 300) return "INVALID_COLLEGE";
        if (ref.campus() != null && ref.campus().length() > 300) return "INVALID_CAMPUS";
        if (ref.majorId() == null || ref.majorId().isBlank() || ref.majorId().length() > 300) return "INVALID_MAJOR_ID";
        if (ref.dataYear() != null && (ref.dataYear() < 2000 || ref.dataYear() > 2099)) return "INVALID_DATA_YEAR";
        if (ref.planYear() != null && (ref.planYear() < 2000 || ref.planYear() > 2099)) return "INVALID_PLAN_YEAR";
        return null;
    }
}

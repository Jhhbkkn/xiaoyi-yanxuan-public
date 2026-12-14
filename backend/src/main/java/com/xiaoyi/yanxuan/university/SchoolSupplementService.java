package com.xiaoyi.yanxuan.university;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.xiaoyi.yanxuan.common.BusinessException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.StreamSupport;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;

@Service
@Transactional(readOnly = true)
public class SchoolSupplementService {
    private static final Pattern SCOPED_CODE = Pattern.compile("^(\\d{6}|\\d{4}[A-Z]\\d)(?![A-Z0-9])");
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final StructuredAdmissionRepository structured;
    private record CachedYears(String hash, List<Integer> years) {}
    private final java.util.Map<String, CachedYears> archiveYearCache = new java.util.HashMap<>();

    public SchoolSupplementService(JdbcTemplate jdbc, ObjectMapper mapper, StructuredAdmissionRepository structured) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.structured = structured;
    }

    public record Supplement(List<JsonNode> annual, List<JsonNode> rules, List<JsonNode> finance, List<JsonNode> transfers, boolean structured, int formatVersion) {
        public Supplement(List<JsonNode> annual,List<JsonNode> rules,List<JsonNode> finance,List<JsonNode> transfers) { this(annual,rules,finance,transfers,false,0); }
    }
    private Supplement withStructured(String school,String recordId,Supplement source) {
        return structured.read(school,recordId).map(data->new Supplement(data.annual(),source.rules(),source.finance(),data.transfers(),true,data.version())).orElse(source);
    }

    /** Only changed archive documents are parsed; the hash inventory also detects deletions. */
    public synchronized List<Integer> archiveAdmissionYears() {
        var headers = jdbc.query("SELECT document_path,content_sha256 FROM school_reference_archive WHERE document_path LIKE '各校/%/资料.json'",
                (rs, index) -> new String[]{rs.getString(1),rs.getString(2)});
        var active = new java.util.HashSet<String>();
        var changed = new java.util.ArrayList<String>();
        for (var header : headers) {
            active.add(header[0]);
            var previous = archiveYearCache.get(header[0]);
            if (previous == null || !previous.hash().equals(header[1])) changed.add(header[0]);
        }
        archiveYearCache.keySet().retainAll(active);
        if (!changed.isEmpty()) jdbc.query("SELECT document_path,content_sha256,content FROM school_reference_archive WHERE document_path IN ("
                + String.join(",", java.util.Collections.nCopies(changed.size(),"?")) + ")", rs -> {
            var years = new java.util.TreeSet<Integer>();
            for (JsonNode row : json(rs.getString(3)).path("annual")) {
                if (row.path("year").isInt() && row.path("year").asInt() >= 2000 && row.path("year").asInt() <= 2099) years.add(row.path("year").asInt());
            }
            archiveYearCache.put(rs.getString(1),new CachedYears(rs.getString(2),List.copyOf(years)));
        },changed.toArray());
        return java.util.stream.Stream.concat(archiveYearCache.values().stream().flatMap(v->v.years().stream()),
                jdbc.queryForList("SELECT DISTINCT admission_year FROM structured_admission_annual",Integer.class).stream()).distinct().sorted().toList();
    }
    private record MajorScope(String college, String code) {}

    /** Read annual rows once per school for candidate batches. Shared references stay on the rows. */
    public java.util.Map<String,List<JsonNode>> annualByRecord(String name) {
        var archive = jdbc.queryForList("SELECT content FROM school_reference_archive WHERE document_path=?",
                String.class, "各校/" + name + "/资料.json");
        var result = new java.util.HashMap<String,List<JsonNode>>();
        var stored=structured.read(name,null);
        if(stored.isPresent()) {
            for(JsonNode row:stored.get().annual()) result.computeIfAbsent(row.path("recordId").asText(),id->new ArrayList<>()).add(row);
            return result;
        }
        if (!archive.isEmpty()) {
            for (JsonNode row : json(archive.get(0)).path("annual")) {
                String record = row.path("recordId").asText("");
                if (!record.isBlank()) result.computeIfAbsent(record, id -> new ArrayList<>()).add(row);
            }
        } else {
            jdbc.query("SELECT record_key,detail_json FROM source_annual_supplement WHERE school_name=? ORDER BY admission_year DESC,direction_key",
                    rs -> { result.computeIfAbsent(rs.getString(1), id -> new ArrayList<>()).add(json(rs.getString(2))); }, name);
        }
        return result;
    }

    public Supplement read(String name, String recordId) {
        if (jdbc.queryForObject("SELECT COUNT(*) FROM source_school_record WHERE school_name=?", Integer.class, name) == 0) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "未找到该院校");
        }
        MajorScope major = recordId == null ? null : jdbc.query("""
                SELECT college_name, major_code FROM source_major_record WHERE school_name=? AND record_key=?
                """, (rs, row) -> new MajorScope(rs.getString(1), rs.getString(2)), name, recordId)
                .stream().findFirst().orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "未找到该专业"));
        List<String> currentArchive = jdbc.queryForList(
                "SELECT content FROM school_reference_archive WHERE document_path=?",
                String.class, "各校/" + name + "/资料.json");
        if (!currentArchive.isEmpty()) {
            return withStructured(name,recordId,fromArchive(name, recordId, major, json(currentArchive.get(0))));
        }
        String query = """
                SELECT a.detail_json FROM source_annual_supplement a
                JOIN source_major_record m ON m.record_key=a.record_key AND m.school_name=a.school_name
                WHERE a.school_name=?
                """;
        String order = " ORDER BY a.admission_year DESC,a.record_key,a.direction_key";
        List<JsonNode> annual = recordId == null
                ? jdbc.query(query + order, (rs, row) -> json(rs.getString(1)), name)
                : jdbc.query(query + " AND a.record_key=?" + order, (rs, row) -> json(rs.getString(1)), name, recordId);
        var rules = new ArrayList<>(jdbc.query(
                "SELECT detail_json FROM source_retest_supplement WHERE school_name=? ORDER BY rule_year DESC,college_name",
                (rs, row) -> json(rs.getString(1)), name));
        rules.addAll(jdbc.query("""
                SELECT detail_json FROM source_scoped_retest_supplement
                WHERE school_name=? ORDER BY rule_year DESC,college_name,rule_key
                """, (rs, row) -> json(rs.getString(1)), name));
        var finance = jdbc.query("SELECT detail_json FROM source_finance_supplement WHERE school_name=? ORDER BY policy_key",
                (rs, row) -> json(rs.getString(1)), name);
        if (major != null) {
            rules.removeIf(rule -> !matchesRule(rule, major, annual) || !matchesCampus(name, major, rule));
            finance = finance.stream().filter(policy -> matchesCampus(name, major, policy)).toList();
        }
        return withStructured(name,recordId,new Supplement(annual, rules, finance, List.of()));
    }

    public JsonNode schoolContext(String name) {
        var context = mapper.createObjectNode();
        var rows = jdbc.queryForList("SELECT content FROM school_reference_archive WHERE document_path=?", String.class, "各校/" + name + "/资料.json");
        if (!rows.isEmpty()) {
            JsonNode archive = json(rows.get(0));
            for (String key : List.of("source", "subjects", "retainedPlans2027", "sharedScopes", "scopedStatistics", "pendingCatalogMajors", "sourceEvidence", "transferAdmissions", "transferReview", "review"))
                if (archive.has(key)) context.set(key, archive.get(key));
        }
        structured.read(name,null).ifPresent(data->{context.set("structuredTransferAdmissions",mapper.valueToTree(data.transfers()));context.put("structuredFormatVersion",data.version());});
        context.put("scopeNotice", "院校层面的原始材料，可能包含其他学院或未绑定方向；不得作为当前专业的独立统计值，需逐项核对适用范围。");
        return context;
    }

    private Supplement fromArchive(String school, String recordId, MajorScope major, JsonNode archive) {
        List<JsonNode> annual = new ArrayList<>();
        for (JsonNode row : archive.path("annual")) {
            if (recordId != null && !recordId.equals(row.path("recordId").asText())) {
                continue;
            }
            var shared = mapper.createArrayNode();
            for (JsonNode scope : archive.path("sharedScopes")) {
                if (StreamSupport.stream(row.path("sharedFieldRefs").spliterator(), false)
                        .anyMatch(ref -> ref.asText().equals(scope.path("id").asText()))) {
                    shared.add(scope);
                }
            }
            ((ObjectNode) row).set("sharedScopes", shared);
            annual.add(row);
        }
        var rules = StreamSupport.stream(archive.path("rules").spliterator(), false)
                .filter(rule -> major == null || matchesRule(rule, major, annual) && matchesCampus(school, major, rule))
                .toList();
        var finance = StreamSupport.stream(archive.path("finance").spliterator(), false)
                .filter(policy -> major == null || matchesCampus(school, major, policy))
                .toList();
        var transfers = StreamSupport.stream(archive.path("transferAdmissions").spliterator(), false)
                .filter(row -> recordId == null || row.path("recordId").isNull() || row.path("recordId").isMissingNode()
                        || recordId.equals(row.path("recordId").asText()))
                .toList();
        return new Supplement(annual, rules, finance, transfers);
    }

    private static boolean matchesRule(JsonNode rule, MajorScope major, List<JsonNode> annual) {
        String population = rule.path("population").asText("");
        if (population.equals("学硕") || population.equals("专硕")) {
            var degrees = annual.stream().map(row -> row.path("degree").asText(""))
                    .filter(degree -> degree.equals("学硕") || degree.equals("专硕")).distinct().toList();
            if (!degrees.isEmpty() && !degrees.contains(population)) {
                return false;
            }
        }
        String college = rule.path("college").asText("");
        if (!college.isBlank()) {
            return college.equals(major.college());
        }
        var scope = normalized(rule.path("scopeRaw").asText(rule.path("collegeRaw").asText("")));
        if (scope.isBlank()) {
            return true;
        }
        var code = SCOPED_CODE.matcher(scope);
        if (code.find()) {
            return code.group(1).equals(major.code());
        }
        String department = scope.replaceFirst("(?:学硕|专硕)$", "");
        return matchesDepartment(major.college(), department) || annual.stream()
                .anyMatch(row -> matchesDepartment(row.path("collegeRaw").asText(""), department));
    }

    private static boolean matchesDepartment(String value, String expected) {
        return departmentName(value).equals(departmentName(expected));
    }

    private static String departmentName(String value) {
        return normalized(value).replaceFirst("\\((?:原[^()]+|国家示范性软件学院|人工智能学院)\\)$", "");
    }

    private static String normalized(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFKC).replaceAll("\\s+", "");
    }

    private static boolean matchesCampus(String school, MajorScope major, JsonNode policy) {
        String chapter = policy.path("sourceChapter").asText("");
        if (!school.equals("华北电力大学") || chapter.isBlank()) {
            return true;
        }
        return chapter.equals(major.college().equals("计算机系") ? "华北电力大学（保定）" : "华北电力大学（北京）");
    }

    private JsonNode json(String value) {
        try {
            return mapper.readTree(value);
        } catch (Exception e) {
            throw new IllegalStateException("补充资料格式错误", e);
        }
    }
}

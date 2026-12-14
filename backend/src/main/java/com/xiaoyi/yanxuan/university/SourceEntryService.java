package com.xiaoyi.yanxuan.university;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xiaoyi.yanxuan.common.BusinessException;
import com.xiaoyi.yanxuan.common.PageResponse;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-only, bounded evidence retrieval. This service does not call a model or estimate admission odds. */
@Service
@Transactional(readOnly = true)
public class SourceEntryService {
    private static final List<String> ADMISSION_METRICS = List.of("复试线", "复试人数", "录取人数", "复录比", "拟录取均分", "进复单科及总分均分");
    private static final List<String> CONSTRAINTS = List.of(
            "提供当前专业全部已收录年度字段与适用的补充资料，缺失年份和字段明确标注；录取年度与招生计划年度分别保留。多年度变化只比较同专业、同方向、同口径且有依据的数据。",
            "拟招生人数、统考计划与实际录取人数不能混用；不自动计算复录比或录取概率。",
            "共同范围、待核对、跨列、调剂和含说明的数值不能当作独立同口径数据相加或排名。",
            "学位类型、学习方式、校区和单列方向缺失时不从专业代码或专业名称推定。",
            "学校登记地区不保证等于具体学院或校区的实际培养地点。",
            "来源为已收录整理资料，不等同于目标年份官方招生公告；不提供冲稳保或匹配评分。"
    );
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final SourceSchoolRepository catalog;
    private final SchoolSupplementService supplements;

    public SourceEntryService(JdbcTemplate jdbc, ObjectMapper mapper, SourceSchoolRepository catalog, SchoolSupplementService supplements) {
        this.jdbc = jdbc; this.mapper = mapper; this.catalog = catalog; this.supplements = supplements;
    }

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Availability(Integer dataYear, Integer planYear, boolean historicalTrendAvailable, String source,
                               List<Integer> admissionYears, List<Integer> planYears) {}
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Identity(String recordId, String school, String college, String campus, String majorCode,
                           String majorCodeRaw, String majorNameRaw, String directionRaw, String degreeTypeRaw,
                           String studyModeRaw, Integer dataYear, Integer planYear) {}
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record EvidenceFile(String filename, String sha256) {}
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Provenance(String description, String collectedOn, List<EvidenceFile> screenshots, JsonNode screenshotRow,
                             String snapshotSha256, String recordId, String verificationStatus, JsonNode documents) {}
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Subjects(String publicCombinationRaw, String professionalCodeRaw, String professionalNameRaw,
                           Integer markedYear, String basis, boolean pending, String applicability) {}
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Metric(String label, Integer year, String raw, BigDecimal numericValue, String availability,
                         String sharedKey, String sharedScope, String status, JsonNode detail,
                         boolean comparable, List<String> comparisonBlockers) {}
    public record YearBlock(Integer year, Map<String, Metric> metrics) {}
    public record History(List<YearBlock> admissionYears, List<YearBlock> planYears,
                          List<Integer> recordedAdmissionYears, List<Integer> recordedPlanYears,
                          List<Integer> expectedAdmissionYears, List<Integer> missingAdmissionYears,
                          Map<Integer, List<String>> missingFieldsByYear, Map<String, SourceSchoolRepository.Field> recordedFields,
                          SchoolSupplementService.Supplement supplement) {}
    public record Entry(Identity identity, String schoolRegion, Subjects subjects, YearBlock admissionData,
                        YearBlock enrollmentPlan, Provenance provenance, String remarksRaw,
                        List<String> missingFields, List<String> warnings, List<String> schoolLevels, History history) {}
    public record Context(Instant retrievedAt, Availability availability, Integer targetYear, List<Entry> entries,
                          List<String> comparabilityWarnings, List<String> constraints, Map<String, JsonNode> schoolMaterials) {}
    public record SearchResult(Availability availability, Integer targetYear, PageResponse<Entry> page, List<String> constraints) {}

    public Availability availability() {
        Integer dataYear = null, planYear = null;
        Set<Integer> admissionYears = new java.util.TreeSet<>(), planYears = new java.util.TreeSet<>();
        for (String field : jdbc.queryForList("SELECT DISTINCT field_name FROM source_major_field", String.class)) {
            if (!field.matches("^\\d{2}.+")) continue;
            int year = 2000 + Integer.parseInt(field.substring(0, 2));
            String label = field.substring(2);
            if (ADMISSION_METRICS.contains(label)) { admissionYears.add(year); dataYear = dataYear == null ? year : Math.max(year, dataYear); }
            if (label.equals("拟招生人数")) { planYears.add(year); planYear = planYear == null ? year : Math.max(year, planYear); }
        }
        admissionYears.addAll(jdbc.queryForList("SELECT DISTINCT admission_year FROM source_annual_supplement", Integer.class));
        admissionYears.addAll(supplements.archiveAdmissionYears());
        return new Availability(dataYear, planYear, admissionYears.size() > 1, "基础记录与补充资料的实际收录年份，不按当前日期推定", List.copyOf(admissionYears), List.copyOf(planYears));
    }

    /** Exact public identities only: never guess an institute/campus from a shared major code. */
    public List<String> mentionedRecords(String question, List<String> history) {
        List<String> ids = jdbc.queryForList("SELECT record_key FROM source_major_record ORDER BY record_key", String.class);
        List<String> schools = jdbc.queryForList("SELECT school_name FROM source_school_record ORDER BY school_name", String.class);
        List<String> texts = new ArrayList<>(); texts.add(question);
        if (Pattern.compile("它|这所|这个|这条").matcher(question).find()) {
            for (int i = history.size()-1; i >= 0; i--) texts.add(history.get(i));
        }
        for (String text : texts) {
            var exact = ids.stream().filter(id -> Pattern.compile("(?<![A-Za-z0-9_-])" + Pattern.quote(id) + "(?![A-Za-z0-9_-])").matcher(text).find()).limit(4).toList();
            if (!exact.isEmpty()) return exact;
            var named = schools.stream().filter(text::contains).toList();
            if (!named.isEmpty()) {
                var selected = jdbc.queryForList("SELECT record_key FROM source_major_record WHERE school_name IN ("
                        + String.join(",", java.util.Collections.nCopies(named.size(), "?")) + ") ORDER BY school_name,college_name,record_key LIMIT 4", String.class, named.toArray());
                return selected;
            }
        }
        return List.of();
    }

    public SearchResult search(String school, String college, String campus, String keyword, String province,
                               String subject, int page, int size, Integer dataYear, Integer planYear, Integer targetYear) {
        if (page < 1 || size < 1 || size > 50) throw badRequest("page 必须大于等于 1，size 必须为 1–50。");
        Availability available = validateYears(dataYear, planYear, targetYear);
        StringBuilder where = new StringBuilder(" FROM source_major_record m JOIN source_school_record s ON s.school_name=m.school_name JOIN source_college_record c ON c.school_name=m.school_name AND c.college_name=m.college_name WHERE 1=1");
        List<Object> args = new ArrayList<>();
        exact(where, args, "m.school_name", school, 100); exact(where, args, "m.college_name", college, 200);
        exact(where, args, "COALESCE(c.campus,'')", campus, 100); exact(where, args, "s.province", province, 50);
        if (keyword != null && !keyword.isBlank()) {
            if (keyword.length() > 100) throw badRequest("搜索关键词最长 100 字。");
            where.append(" AND (m.school_name LIKE ? ESCAPE '!' OR m.college_name LIKE ? ESCAPE '!' OR m.major_name LIKE ? ESCAPE '!' OR m.major_code = ? OR m.record_key = ?)");
            String like = "%" + keyword.trim().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
            args.addAll(List.of(like, like, like, keyword.trim(), keyword.trim()));
        }
        if (subject != null && !subject.isBlank()) {
            if (subject.length() > 100) throw badRequest("专业课关键词过长。");
            // Parse actual metadata before pagination; works identically in MySQL and isolated H2 tests.
            List<String> subjectIds = jdbc.query("SELECT m.record_key,m.subject_json" + where,
                    (rs, row) -> subject.trim().equals(text(json(rs.getString(2)), "代码")) ? rs.getString(1) : null,
                    args.toArray()).stream().filter(Objects::nonNull).toList();
            if (subjectIds.isEmpty()) return new SearchResult(available, targetYear, new PageResponse<>(List.of(), 0, page, size, 0), CONSTRAINTS);
            where.append(" AND m.record_key IN (").append(String.join(",", java.util.Collections.nCopies(subjectIds.size(), "?"))).append(")");
            args.addAll(subjectIds);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + where, Long.class, args.toArray());
        List<Object> paged = new ArrayList<>(args); paged.add(size); paged.add(((long)page - 1) * size);
        List<String> ids = jdbc.queryForList("SELECT m.record_key" + where + " ORDER BY m.school_name,m.record_key LIMIT ? OFFSET ?", String.class, paged.toArray());
        List<Entry> entries = read(ids, available, targetYear, dataYear, planYear);
        long count = total == null ? 0 : total;
        return new SearchResult(available, targetYear, new PageResponse<>(entries, count, page, size, (count + size - 1) / size), CONSTRAINTS);
    }

    public Context context(List<String> ids, Integer dataYear, Integer planYear, Integer targetYear) {
        if (ids == null || ids.isEmpty() || ids.size() > 20) throw badRequest("必须提供 1–20 个具体专业记录 ID。");
        if (ids.stream().anyMatch(id -> id == null || id.isBlank() || id.length() > 64)) throw badRequest("专业记录 ID 格式无效。");
        if (new LinkedHashSet<>(ids).size() != ids.size()) throw badRequest("专业记录 ID 重复，请分别指定具体条目。");
        Availability available = validateYears(dataYear, planYear, targetYear);
        List<Entry> entries = read(ids, available, targetYear, dataYear, planYear);
        Set<String> warnings = new LinkedHashSet<>();
        if (entries.stream().map(e -> e.subjects().publicCombinationRaw() + "|" + e.subjects().professionalCodeRaw()).distinct().count() > 1)
            warnings.add("考试科目组合不同或缺失，不能仅凭总分比较备考难度。");
        if (entries.stream().anyMatch(e -> !e.missingFields().isEmpty())) warnings.add("存在缺失字段，请查看每个条目的 missingFields，不能假定报考口径一致。");
        if (entries.stream().map(e -> e.identity().degreeTypeRaw()).filter(Objects::nonNull).distinct().count() > 1)
            warnings.add("学位类型不同，请分别核对学硕与专硕的招生条件。");
        if (entries.stream().map(e -> e.identity().studyModeRaw()).filter(Objects::nonNull).distinct().count() > 1)
            warnings.add("学习方式不同，请分别核对全日制与非全日制的招生条件。");
        if (entries.stream().anyMatch(e -> e.enrollmentPlan().metrics().values().stream().anyMatch(m -> m.sharedScope() != null || m.sharedKey() != null)))
            warnings.add("存在共同招生计划，不得在多个专业间重复相加。");
        Map<String, JsonNode> materials = new LinkedHashMap<>();
        for (Entry entry : entries) materials.computeIfAbsent(entry.identity().school(), supplements::schoolContext);
        return new Context(Instant.now(), available, targetYear, entries, List.copyOf(warnings), CONSTRAINTS, materials);
    }

    public List<Entry> selectionEntries(List<String> ids, Integer targetYear) {
        if (ids.isEmpty() || ids.size() > 50 || new LinkedHashSet<>(ids).size() != ids.size()) throw badRequest("请选择 1–50 个不重复的专业条目。");
        return read(ids, validateYears(null, null, targetYear), targetYear, null, null, true);
    }

    private Availability validateYears(Integer dataYear, Integer planYear, Integer targetYear) {
        Availability available = availability();
        if (dataYear != null && !available.admissionYears().contains(dataYear)) throw badRequest("未收录该录取年份：" + dataYear);
        if (planYear != null && !available.planYears().contains(planYear)) throw badRequest("未收录该拟招生计划年份：" + planYear);
        if (targetYear != null && (targetYear < 2000 || targetYear > 2099)) throw badRequest("目标年份必须为有效的四位年份。");
        return available;
    }

    private List<Entry> read(List<String> ids, Availability available, Integer targetYear, Integer selectedDataYear, Integer selectedPlanYear) {
        return read(ids, available, targetYear, selectedDataYear, selectedPlanYear, false);
    }

    private List<Entry> read(List<String> ids, Availability available, Integer targetYear, Integer selectedDataYear, Integer selectedPlanYear, boolean annualOnly) {
        if (ids.isEmpty()) return List.of();
        String placeholders = String.join(",", java.util.Collections.nCopies(ids.size(), "?"));
        Map<String, String> schoolsById = new LinkedHashMap<>();
        jdbc.query("SELECT record_key,school_name FROM source_major_record WHERE record_key IN (" + placeholders + ")", rs -> {
            schoolsById.put(rs.getString(1), rs.getString(2));
        }, ids.toArray());
        for (String id : ids) if (!schoolsById.containsKey(id)) throw new BusinessException(HttpStatus.NOT_FOUND, "未找到具体专业记录：" + id);
        Map<String, SourceSchoolRepository.School> schools = new LinkedHashMap<>();
        Map<String, JsonNode> snapshots = new LinkedHashMap<>();
        Map<String, String> hashes = new LinkedHashMap<>();
        Map<String, Map<String, List<JsonNode>>> annualRows = new LinkedHashMap<>();
        for (String name : new LinkedHashSet<>(schoolsById.values())) {
            schools.put(name, catalog.readSchools(name).get(0));
            String original = jdbc.queryForObject("SELECT original_json FROM source_school_record WHERE school_name=?", String.class, name);
            snapshots.put(name, json(original));
            if (annualOnly) annualRows.put(name, supplements.annualByRecord(name));
            else hashes.put(name, correctionsHash(name, original));
        }
        List<Entry> result = new ArrayList<>();
        for (String id : ids) {
            SourceSchoolRepository.School school = schools.get(schoolsById.get(id));
            for (SourceSchoolRepository.College college : school.colleges()) {
                for (SourceSchoolRepository.Major major : college.majors()) if (id.equals(major.id())) {
                    JsonNode snapshot = snapshots.get(school.name());
                    JsonNode original = findOriginal(snapshot, college.name(), id);
                    var supplement = annualOnly
                            ? new SchoolSupplementService.Supplement(annualRows.get(school.name()).getOrDefault(id, List.of()), List.of(), List.of(), List.of())
                            : supplements.read(school.name(), id);
                    result.add(entry(school, college, major, snapshot, original, hashes.get(school.name()), available, targetYear, selectedDataYear, selectedPlanYear, supplement));
                }
            }
        }
        if (result.size() != ids.size()) throw new IllegalStateException("专业资料身份不一致，暂不提供分析上下文。");
        return result;
    }

    private String correctionsHash(String name,String original) {return catalog.effectiveHash(name,original);}

    private Entry entry(SourceSchoolRepository.School school, SourceSchoolRepository.College college, SourceSchoolRepository.Major major,
                        JsonNode snapshot, JsonNode original, String hash, Availability years, Integer targetYear, Integer selectedDataYear, Integer selectedPlanYear,
                        SchoolSupplementService.Supplement supplement) {
        History history = history(major, original, years.admissionYears(), supplement);
        Integer dataYear = selectedDataYear != null ? selectedDataYear : latestBaseYear(major, false);
        Integer planYear = selectedPlanYear != null ? selectedPlanYear : latestBaseYear(major, true);
        Identity identity = new Identity(major.id(), school.name(), college.name(), college.campus(), major.code(), major.codeRaw(),
                major.name(), text(original, "研究方向原文"), text(original, "学位类型原文"), text(original, "学习方式原文"), dataYear, planYear);
        List<String> missing = new ArrayList<>(), warnings = new ArrayList<>();
        if (identity.campus() == null || identity.campus().isBlank()) missing.add("identity.campus");
        if (identity.majorCode() == null || identity.majorCode().isBlank()) missing.add("identity.majorCode");
        if (identity.directionRaw() == null) missing.add("identity.directionRaw");
        if (identity.degreeTypeRaw() == null) missing.add("identity.degreeTypeRaw");
        if (identity.studyModeRaw() == null) missing.add("identity.studyModeRaw");
        Map<String, Metric> admission = new LinkedHashMap<>(), plan = new LinkedHashMap<>();
        for (String label : ADMISSION_METRICS) admission.put(label, metric(major, original, label, dataYear, missing));
        plan.put("拟招生人数", metric(major, original, "拟招生人数", planYear, missing));
        // The source snapshot does not separately provide these categories. Never substitute the aggregate plan.
        for (String label : List.of("统考计划人数", "推免人数")) plan.put(label, missingMetric(label, planYear, missing));
        String basis = major.subjectBasis();
        boolean suppliedRule = basis != null && (basis.contains("用户") || basis.contains("默认") || basis.contains("补记"));
        Subjects subjects = new Subjects(major.publicSubject(), major.subject(), major.subjectName(), major.subjectYear(), basis,
                major.subjectPending(), "需核对具体年份招生公告，不将用户补记视为官方确认");
        if (major.publicSubject() == null || major.publicSubject().isBlank()) missing.add("subjects.publicCombinationRaw");
        if (major.subject() == null || major.subject().isBlank()) missing.add("subjects.professionalCodeRaw");
        if (suppliedRule || major.subjectPending()) warnings.add("专业课含用户补记规则或待核对项，不能直接当作已确认科目。");
        if (major.subjectYear() != null && targetYear != null && !major.subjectYear().equals(targetYear)) warnings.add("专业课标注年份与目标年份不同。");
        if (targetYear != null && (!targetYear.equals(years.dataYear()) || !targetYear.equals(years.planYear()))) warnings.add("目标年份、录取资料年份与拟招生计划年份分别记录，不能互相代替。");
        if (!missing.isEmpty()) warnings.add("缺失字段不作推定，请核对学院、校区、具体方向、学位类型、学习方式及报考资格。");
        warnings.add("地区为学校登记地区，不能替代学院或校区的实际培养地点。");
        JsonNode collection = snapshot.path("采集信息");
        Provenance provenance = new Provenance(text(collection, "来源"), text(collection, "采集日期"), evidenceFiles(collection, original),
                original.path("截图行号").isMissingNode() ? null : original.path("截图行号"), hash, major.id(), "整理资料，非目标年份官方招生公告的完整核验", collection.path("来源文件").isArray() ? collection.path("来源文件") : mapper.createArrayNode());
        if (provenance.description() == null) missing.add("provenance.description");
        if (provenance.screenshots().isEmpty() && provenance.documents().isEmpty()) missing.add("provenance.screenshots");
        String region = String.join(" · ", new LinkedHashSet<>(java.util.stream.Stream.of(school.province(), school.city()).filter(Objects::nonNull).filter(s -> !s.isBlank()).toList()));
        List<String> levels = new ArrayList<>();
        if (school.is985()) levels.add("985");
        if (school.is211()) levels.add("211");
        if (school.isDoubleFirstClass()) levels.add("双一流");
        if (!school.is985() && !school.is211()) levels.add("双非");
        if (!history.missingAdmissionYears().isEmpty()) warnings.add("未收录录取年度：" + history.missingAdmissionYears());
        return new Entry(identity, region, subjects, new YearBlock(dataYear, admission), new YearBlock(planYear, plan),
                provenance, major.fields().containsKey("备注") ? major.fields().get("备注").raw() : null, List.copyOf(missing), List.copyOf(warnings), List.copyOf(levels), history);
    }

    private static Integer latestBaseYear(SourceSchoolRepository.Major major, boolean plan) {
        return major.fields().keySet().stream().filter(k -> k.matches("^\\d{2}.+"))
                .filter(k -> plan ? k.substring(2).equals("拟招生人数") : ADMISSION_METRICS.contains(k.substring(2)))
                .map(k -> 2000 + Integer.parseInt(k.substring(0,2))).max(Integer::compareTo).orElse(null);
    }

    private History history(SourceSchoolRepository.Major major, JsonNode original, List<Integer> expected, SchoolSupplementService.Supplement supplement) {
        Set<Integer> recorded = new java.util.TreeSet<>(), planRecorded = new java.util.TreeSet<>();
        Map<Integer, Map<String, Metric>> admissions = new java.util.TreeMap<>(), plans = new java.util.TreeMap<>();
        for (String key : major.fields().keySet()) {
            if (!key.matches("^\\d{2}.+")) continue;
            int year = 2000 + Integer.parseInt(key.substring(0,2)); String label = key.substring(2);
            boolean isPlan = label.contains("拟招生") || label.contains("计划") || label.contains("推免");
            Metric value = metric(major, original, label, year, new ArrayList<>());
            (isPlan ? plans : admissions).computeIfAbsent(year, y -> new LinkedHashMap<>()).put(label, value);
            if (!value.availability().equals("MISSING")) (isPlan ? planRecorded : recorded).add(year);
        }
        for (JsonNode row : supplement.annual()) if (row.path("year").isInt()) {
            recorded.add(row.path("year").asInt());
            if (row.hasNonNull("plan") || row.hasNonNull("planRaw")) planRecorded.add(row.path("year").asInt());
        }
        Set<Integer> expectedYears = new java.util.TreeSet<>(expected); expectedYears.addAll(recorded);
        if (!expectedYears.isEmpty()) for (int year = expectedYears.iterator().next(), last = java.util.Collections.max(expectedYears); year <= last; year++) expectedYears.add(year);
        Map<Integer, List<String>> gaps = new LinkedHashMap<>();
        Map<String,String> annualLabels = Map.of("复试线","cutoff", "复试人数","entrantsRaw", "录取人数","admittedRaw", "复录比","ratioRaw", "拟录取均分","admittedMean", "进复单科及总分均分","entrantMean");
        for (Integer year : expectedYears) {
            List<String> missing = new ArrayList<>();
            for (String label : ADMISSION_METRICS) {
                Metric base = admissions.getOrDefault(year, Map.of()).get(label);
                boolean present = base != null && !base.availability().equals("MISSING");
                String field = annualLabels.get(label);
                if (!present && field != null) present = supplement.annual().stream().filter(r -> r.path("year").asInt() == year)
                        .anyMatch(r -> r.hasNonNull(field) && !r.path(field).asText().isBlank() && !List.of("/","—","-").contains(r.path(field).asText().trim()));
                if (!present) missing.add(label);
            }
            gaps.put(year, missing);
        }
        return new History(admissions.entrySet().stream().map(e -> new YearBlock(e.getKey(), e.getValue())).toList(),
                plans.entrySet().stream().map(e -> new YearBlock(e.getKey(), e.getValue())).toList(), List.copyOf(recorded), List.copyOf(planRecorded),
                List.copyOf(expectedYears), expectedYears.stream().filter(y -> !recorded.contains(y)).toList(), gaps, major.fields(), supplement);
    }

    private Metric metric(SourceSchoolRepository.Major major, JsonNode original, String label, Integer year, List<String> missing) {
        String key = year == null ? "" : String.valueOf(year).substring(2) + label;
        SourceSchoolRepository.Field field = major.fields().get(key);
        if (field == null) return missingMetric(label, year, missing);
        String raw = field.raw(), status = field.status();
        String sharedKey = text(original.path("专业详细信息").path(key), "合并单元格ID");
        List<String> blockers = new ArrayList<>();
        boolean absent = raw == null || raw.isBlank() || List.of("/", "—", "-").contains(raw.trim());
        if (absent) { blockers.add("MISSING_VALUE"); missing.add((label.equals("拟招生人数") ? "enrollmentPlan." : "admissionData.") + label); }
        if (sharedKey != null || field.shared() != null) blockers.add("SHARED_SCOPE");
        if (status != null && Pattern.compile("待核对|调剂|跨列|占位|不明|推免|专项|全院|全校|合计").matcher(status).find()) blockers.add("SOURCE_STATUS_REQUIRES_REVIEW");
        for (SourceSchoolRepository.CrossField cross : major.crossFields()) if (cross.fields().contains(key)) blockers.add("CROSS_COLUMN:" + cross.raw() + (cross.description() == null ? "" : "；" + cross.description()));
        BigDecimal number = !absent && raw.trim().matches("\\d+(\\.\\d+)?") ? new BigDecimal(raw.trim()) : null;
        if (number == null && !absent) blockers.add("ANNOTATED_OR_NON_SCALAR_VALUE");
        if (number != null && number.signum() == 0 && (label.contains("分") || label.equals("复试线"))) blockers.add("ZERO_SCORE_REQUIRES_REVIEW");
        boolean comparable = blockers.isEmpty();
        return new Metric(label, year, raw, comparable ? number : null, absent ? "MISSING" : number != null && number.signum() == 0 ? "RECORDED_ZERO" : "RECORDED",
                sharedKey, field.shared(), status, field.detail(), comparable, List.copyOf(new LinkedHashSet<>(blockers)));
    }

    private Metric missingMetric(String label, Integer year, List<String> missing) {
        missing.add((label.equals("拟招生人数") || label.equals("统考计划人数") || label.equals("推免人数") ? "enrollmentPlan." : "admissionData.") + label);
        return new Metric(label, year, null, null, "MISSING", null, null, null, null, false, List.of("MISSING_VALUE"));
    }

    private List<EvidenceFile> evidenceFiles(JsonNode collection, JsonNode original) {
        Map<String, String> hashes = new LinkedHashMap<>();
        if (text(collection, "截图文件") != null) hashes.put(filename(text(collection, "截图文件")), text(collection, "截图SHA256"));
        for (JsonNode item : collection.path("来源截图")) if (text(item, "截图文件") != null) hashes.put(filename(text(item, "截图文件")), text(item, "截图SHA256"));
        Set<String> names = new LinkedHashSet<>();
        if (text(original, "截图文件") != null) names.add(filename(text(original, "截图文件")));
        JsonNode references = original.path("来源截图");
        if (references.isTextual()) names.add(filename(references.asText()));
        else for (JsonNode item : references) {
            String name = item.isTextual() ? item.asText() : text(item, "截图文件");
            if (name != null) names.add(filename(name));
        }
        if (names.isEmpty()) names.addAll(hashes.keySet());
        return names.stream().limit(20).map(name -> new EvidenceFile(name, hashes.get(name))).toList();
    }

    private JsonNode findOriginal(JsonNode snapshot, String college, String id) {
        for (JsonNode c : snapshot.path("学校").path("学院")) if (college.equals(text(c, "名称")))
            for (JsonNode m : c.path("专业")) if (id.equals(text(m, "记录ID"))) return m;
        return mapper.createObjectNode();
    }
    private JsonNode json(String value) {
        if (value == null || value.isBlank()) return mapper.createObjectNode();
        try { return mapper.readTree(value); } catch (Exception e) { throw new IllegalStateException("原始资料快照格式错误", e); }
    }
    private static String sha256(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }
    private static String text(JsonNode node, String field) { return node.path(field).isValueNode() && !node.path(field).isNull() ? node.path(field).asText() : null; }
    private static String filename(String value) { String name = value.replace('\\', '/'); return name.substring(name.lastIndexOf('/') + 1); }
    private static void exact(StringBuilder where, List<Object> args, String column, String value, int max) {
        if (value != null) { if (value.length() > max) throw badRequest("筛选条件过长。"); where.append(" AND ").append(column).append(" = ?"); args.add(value.trim()); }
    }
    private static BusinessException badRequest(String message) { return new BusinessException(HttpStatus.BAD_REQUEST, message); }
}

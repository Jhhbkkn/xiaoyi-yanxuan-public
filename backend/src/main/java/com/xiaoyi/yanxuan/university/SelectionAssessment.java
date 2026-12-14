package com.xiaoyi.yanxuan.university;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.Set;
import java.util.regex.Pattern;

public final class SelectionAssessment {
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Year(int year, Double cutoff, Double totalDifference, Double admissionScore, String admissionMetric,
                       Double admissionDifference, List<String> subjectShortfalls, String scopeNote, Boolean passes,
                       boolean canConfirm, boolean confirmedByUser, boolean completeSubjectLines, boolean scoresOnly) {}
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Result(String band, String reason, Double mockTotal, Double secondMockTotal,
                         int passedYears, int comparableYears, int verifiedSubjectYears,
                         String evidenceLevel, Double cutoffMargin, List<Year> years, List<String> checks) {}

    private static final String PENDING = "待评估";
    private static final List<Integer> RECENT_ADMISSION_YEARS = List.of(2024, 2025, 2026);
    // 286 scoped records: 80th/90th percentiles of the 2026 line above the 2024–25 maximum.
    // These are historical buffers in points, not calibrated admission probabilities.
    private static final int STABLE_BUFFER = 15;
    private static final int CONSERVATIVE_BUFFER = 27;
    private static final Pattern LIMITED = Pattern.compile("调剂|专项|士兵|退役|少干|单列|非一志愿|合计|全院|全校|待核对|跨列|停招");
    private static final Pattern UNVERIFIED = Pattern.compile("用户|默认|补记|待核对");
    private static final Map<String, String> SUBJECT_CODES = Map.of(
            "英语一","201","英语二","204","数学一","301","数学二","302","数学三","303","408","408");
    private SelectionAssessment() {}

    public static Result evaluate(SourceEntryService.Entry entry, JsonNode study, Integer targetYear, Set<Integer> confirmedYears) {
        boolean three = study.path("scoreFormat").asText().equals("three");
        int[] indices = three ? new int[]{0,1,3} : new int[]{0,1,2,3};
        int[] maxima = three ? new int[]{100,100,300} : new int[]{100,100,150,150};
        double[] mock = scores(study.path("scores"), indices, maxima);
        double[] second = scores(study.path("secondMockScores"), indices, maxima);
        Double total = total(mock), secondTotal = total(second);
        List<String> prepared = preparedSubjects(study, three);
        String selectedMode = study.path("studyMode").asText("");
        var identity = entry.identity();
        String mode = Objects.toString(identity.studyModeRaw(), "").trim();
        if (mode.isEmpty() && identity.majorNameRaw().contains("非全日制")) mode = "非全日制";
        if (mode.isEmpty() && identity.majorNameRaw().contains("全日制")) mode = "全日制";
        boolean modeMismatch = !mode.isEmpty() && !selectedMode.isEmpty() && !mode.equals(selectedMode);
        var history = entry.history();
        // Data Mode B: evaluate strictly on the three explicit recent admission years (2024–2026)
        // from the new supplement/archive records; never backfill missing years from legacy screenshot fields.
        var years = new TreeSet<>(RECENT_ADMISSION_YEARS);
        var result = new ArrayList<Year>();
        var usable = new ArrayList<Year>();
        boolean hasAnySupplementRow = false;

        for (int year : years) {
            var rows = history.supplement().annual().stream().filter(row -> row.path("year").asInt() == year).toList();
            if (!rows.isEmpty()) hasAnySupplementRow = true;
            Year annual = year(entry, year, rows, prepared, mock, total, modeMismatch, targetYear, confirmedYears.contains(year));
            result.add(annual);
            if (annual.passes() != null) usable.add(annual);
        }
        int verified = (int) usable.stream().filter(y -> !y.scoresOnly()).count();
        int passed = (int) usable.stream().filter(Year::passes).count();
        double highestCutoff = usable.stream().mapToDouble(Year::cutoff).max().orElse(0);
        Double margin = usable.isEmpty() ? null : difference(total, highestCutoff);
        String evidenceLevel = usable.size() < 2 ? "资料待补" : verified == usable.size() ? "逐科对照" : "分数初筛";
        var checks = new ArrayList<String>();
        if (verified < usable.size()) checks.add("部分年份的初试科目未核实，按已录入分数初筛；报名前请核对当年招生目录。");
        if (usable.stream().anyMatch(y -> !y.completeSubjectLines())) checks.add("部分年份缺少单科线，已纳入的年份按现有分数要求对照。");
        if (result.stream().anyMatch(Year::confirmedByUser)) checks.add("部分历史科目由你对照目录确认。");
        if (mode.isEmpty()) checks.add("资料未明确学习方式，报考前请核对当年目录。");
        int planChange = compareTargetPlan(entry, targetYear);
        if (planChange < 0) checks.add("目标年已知普通统考计划减少，暂缓列为保底参考。");
        if (planChange == 0) checks.add("目标年普通统考计划尚无法和往年对照，需核对名额。");

        String band = PENDING;
        String reason;
        if (total == null) {
            reason = "填写一次完整模考后可评估；目标分另作备考参考。";
        } else if (modeMismatch) {
            reason = "所选学习方式与该条记录不同。";
        } else if (!hasAnySupplementRow) {
            reason = "暂无近三年（2024—2026 年）新版资料，不参与缺乏数据支持的数值分析。";
        } else if (usable.size() < 2) {
            reason = "目前少于两年可用于分数初筛的近三年新版复试线，或已有科目、方向和统计口径存在冲突。";
        } else {
            var benchmarks = typicalBenchmarks(usable);
            if (usable.stream().anyMatch(y -> "基础记录拟录取均分（口径待核对）".equals(y.admissionMetric()) && total < y.admissionScore()))
                checks.add("有基础记录的拟录取均分高于模考；该均分的考生范围还需核对。");
            long reached = benchmarks.stream().filter(y -> total >= y.admissionScore()).count();
            double lowerMock = secondTotal == null ? total : Math.min(total, secondTotal);
            String summary = "已达到 " + passed + "/" + usable.size() + " 年已录入的分数要求。";
            boolean stable = passed == usable.size() && margin >= STABLE_BUFFER
                    && (benchmarks.isEmpty() || reached * 2 > benchmarks.size());
            if (!stable) {
                band = "冲刺参考";
                reason = summary + (margin < STABLE_BUFFER ? "相对历史最高复试线还需预留 " + STABLE_BUFFER + " 分的历史波动余量。"
                        : "已录入的部分单科线或多数录取成绩参考值仍有差距。");
            } else {
                band = "稳妥参考";
                reason = summary + "比历史最高复试线高 " + margin + " 分。"
                        + (benchmarks.isEmpty() ? "录取成绩参考值仍待补充。" : "达到 " + reached + "/" + benchmarks.size() + " 年录取成绩参考值。");
                if (planChange >= 0 && secondTestPasses(entry, usable, second)
                        && hasConservativeMargin(usable, benchmarks, highestCutoff, lowerMock, secondTotal == null)) {
                    band = "保底参考";
                    reason = summary + "模考覆盖历史复试线的波动余量及已收录录取成绩参考值。";
                    if (secondTotal == null) checks.add("本档基于一次模考，建议再用一次同科目模考检查分数是否稳定。");
                }
            }
        }
        return new Result(band, reason, total, secondTotal, passed, usable.size(), verified, evidenceLevel, margin, result, checks);
    }

    private static Year year(SourceEntryService.Entry entry, int year, List<JsonNode> rows,
                             List<String> prepared, double[] mock,
                             Double total, boolean modeMismatch, Integer targetYear, boolean userConfirmed) {
        String direction = Objects.toString(entry.identity().directionRaw(), "").replaceAll("\\s+", "");
        var scoped = rows.stream().filter(r -> rowDirection(r).equals(direction)).toList();
        var row = rows.size() == 1 && direction.isEmpty() ? rows.get(0) : scoped.size() == 1 ? scoped.get(0) : null;
        // Data Mode B: strictly use new recent-year supplement records; never fall back to legacy screenshot fields.
        Double cutoff = row == null ? null : score(row.path("cutoff"));
        Double admission = null;
        String metric = null;
        if (row != null && !reviewedAsUnclear(row, "admittedMedian", "admittedMean", "admittedMin")) {
            admission = score(row.path("admittedMedian"));
            if (admission != null) metric = "录取初试中位数";
            else if ((admission = score(row.path("admittedMean"))) != null) metric = "录取初试均分";
            else if ((admission = score(row.path("admittedMin"))) != null) metric = "录取初试最低分";
        }
        String note = null;
        if (targetYear != null && year >= targetYear) note = "该年度不早于目标年，单独展示。";
        else if (modeMismatch) note = "学习方式不同。";
        else if (rows.isEmpty()) note = "暂无该年度新版资料。";
        else if (row == null || !rowDirection(row).equals(direction) || restricted(row))
            note = "方向、考生范围或统计口径需单独核对。";
        else if (cutoff == null) note = "该年度新版资料缺少可使用的复试总分线。";
        var sourceSubjects = yearSubjects(entry, row, year);
        if (note == null && subjectMismatch(entry, sourceSubjects, prepared, year, mock, row)) note = "已录入科目或试卷组合与模考不一致，该年不参与分档。";
        boolean samePublishedPaper = !prepared.isEmpty() && prepared.equals(sourceSubjects) && prepared.get(prepared.size()-1).equals("408");
        boolean canConfirm = note == null && total != null && !prepared.isEmpty() && !samePublishedPaper;
        boolean confirmed = canConfirm && userConfirmed;
        boolean scoresOnly = !samePublishedPaper && !confirmed && note == null;
        var shortfalls = note == null ? shortfalls(row, mock) : List.<String>of();
        Boolean pass = note == null && total != null ? total >= cutoff && shortfalls.isEmpty() : null;
        if (scoresOnly) note = "该年科目尚未核实，按现有分数初筛。";
        return new Year(year, cutoff, difference(total, cutoff), admission, metric,
                difference(total, admission), shortfalls, note, pass, canConfirm, confirmed, hasAllSubjectLines(row, prepared.size()), scoresOnly);
    }

    private static boolean subjectMismatch(SourceEntryService.Entry entry, List<String> source, List<String> prepared,
                                           int year, double[] mock, JsonNode row) {
        if (mock != null && source.size() >= 3 && source.size() != mock.length) return true;
        if (!source.isEmpty() && !prepared.isEmpty() && !source.equals(prepared)) return true;
        if (row != null && row.path("statusRaw").asText("").contains("自命题") && prepared.contains("408")) return true;
        var subject = entry.subjects();
        String official = subject.professionalCodeRaw();
        return !prepared.isEmpty() && Objects.equals(subject.markedYear(), year) && !subject.pending()
                && !UNVERIFIED.matcher(Objects.toString(subject.basis(), "")).find()
                && official != null && official.matches("[0-9]{3}") && !prepared.get(prepared.size()-1).equals(official);
    }

    private static boolean restricted(JsonNode row) {
        String scope = row.path("population").asText("").replace("一志愿统考", "普通统考");
        return (!scope.isBlank() && !List.of("一志愿","普通统考","统考","普通计划","普通").contains(scope))
                || LIMITED.matcher(row.path("statusRaw").asText("") + row.path("admittedRaw").asText("")
                + row.path("entrantsRaw").asText("")).find()
                || !row.path("sharedFieldRefs").isEmpty()
                || reviewedAsUnclear(row, "identity", "cutoff", "subjects", "subjectCutoffs");
    }

    private static String rowDirection(JsonNode row) {
        String raw = row.path("directionRaw").asText("");
        return (raw.isBlank() ? row.path("direction").asText("") : raw).replaceAll("\\s+", "");
    }

    private static boolean reviewedAsUnclear(JsonNode row, String... fields) {
        for (JsonNode issue : row.path("userReview").path("issues")) {
            String pointer = issue.path("pointer").asText("");
            for (String field : fields) if (pointer.endsWith("/" + field)) return true;
        }
        return false;
    }

    private static List<String> yearSubjects(SourceEntryService.Entry entry, JsonNode row, int year) {
        if (row != null && row.path("subjects").isArray() && !row.path("subjects").isEmpty()) {
            var codes = new ArrayList<String>();
            row.path("subjects").forEach(s -> codes.add(s.path("code").asText()));
            if ((codes.size() == 3 || codes.size() == 4) && codes.stream().allMatch(code -> code.matches("[0-9]{3}"))) return codes;
        }
        var source = entry.subjects();
        if (source.pending() || !Objects.equals(source.markedYear(), year)
                || UNVERIFIED.matcher(Objects.toString(source.basis(), "")).find()) return List.of();
        String publicCodes = Objects.toString(source.publicCombinationRaw(), "").trim();
        // Only explicit subject codes are usable. Legacy combinations such as 11 are not decoded.
        if (!publicCodes.matches("101[ /、,，]+20[14](?:[ /、,，]+30[123])?")) return List.of();
        var codes = new ArrayList<>(List.of(publicCodes.split("[ /、,，]+")));
        codes.add(Objects.toString(source.professionalCodeRaw(), ""));
        return codes;
    }

    private static List<String> preparedSubjects(JsonNode study, boolean three) {
        JsonNode subjects = study.path("examSubjects");
        String english = SUBJECT_CODES.get(subjects.path(1).asText(""));
        if (subjects.path(1).asText("").equals("其他")) english = study.path("otherEnglishSubject").asText("").trim();
        String maths = SUBJECT_CODES.get(subjects.path(2).asText(""));
        String professional = subjects.path(3).asText("");
        if (professional.equals("自命题")) professional = study.path("customSubject").asText("").trim();
        if (english == null || !english.matches("[0-9]{3}") || !professional.matches("[0-9]{3}")) return List.of();
        if (three) return List.of("101", english, professional);
        if (maths == null || !List.of("301","302","303").contains(maths)) return List.of();
        return List.of("101", english, maths, professional);
    }

    private static double[] scores(JsonNode values, int[] indices, int[] maxima) {
        if (!values.isArray() || values.size() > 4) return null;
        var scores = new double[indices.length];
        for (int i = 0; i < indices.length; i++) {
            String value = values.path(indices[i]).asText("").trim();
            if (!value.matches("[0-9]{1,3}(?:\\.[0-9]{1,4})?")) return null;
            scores[i] = Double.parseDouble(value);
            if (scores[i] > maxima[i]) return null;
        }
        return scores;
    }

    private static List<String> shortfalls(JsonNode row, double[] mock) {
        if (row == null || mock == null) return List.of();
        String[][] keys = mock.length == 3 ? new String[][]{{"政治","思想政治理论"},{"英语","外语"},{"业务课一","专业综合","专业课"}}
                : new String[][]{{"政治","思想政治理论"},{"英语","外语"},{"业务课一","数学"},{"业务课二","专业课"}};
        var gaps = new ArrayList<String>();
        for (int i = 0; i < keys.length; i++) {
            Double line = subjectLine(row, keys[i]);
            if (line != null && mock[i] < line) gaps.add(keys[i][0] + "差 " + difference(line, mock[i]) + " 分");
        }
        return gaps;
    }

    private static Double subjectLine(JsonNode row, String[] keys) {
        for (String key : keys) {
            Double value = score(row.path("subjectCutoffs").path(key));
            if (value != null) return value;
        }
        return null;
    }
    private static boolean hasAllSubjectLines(JsonNode row, int subjects) {
        return row != null && row.path("subjectCutoffs").size() == subjects
                && (subjects == 3
                    ? subjectLine(row, new String[]{"业务课一","专业综合","专业课"}) != null
                    : subjectLine(row, new String[]{"业务课一","数学"}) != null && subjectLine(row, new String[]{"业务课二","专业课"}) != null)
                && subjectLine(row, new String[]{"政治","思想政治理论"}) != null
                && subjectLine(row, new String[]{"英语","外语"}) != null;
    }

    private static boolean hasConservativeMargin(List<Year> usable, List<Year> benchmarks, double highestCutoff,
                                                 double lowerMock, boolean singleMock) {
        if (benchmarks.isEmpty()) return false;
        double highestAdmission = benchmarks.stream().mapToDouble(Year::admissionScore).max().orElseThrow();
        double maximumIncrease = 0;
        for (int i = 1; i < usable.size(); i++) {
            maximumIncrease = Math.max(maximumIncrease, usable.get(i).cutoff() - usable.get(i-1).cutoff());
        }
        // With only one mock, protect the comparison to both the cutoff and actual admissions scores.
        double admissionBuffer = singleMock ? STABLE_BUFFER : 0;
        return lowerMock >= Math.max(highestCutoff + Math.max(CONSERVATIVE_BUFFER, maximumIncrease), highestAdmission + admissionBuffer);
    }

    private static boolean secondTestPasses(SourceEntryService.Entry entry, List<Year> usable, double[] second) {
        if (second == null) return true;
        String direction = Objects.toString(entry.identity().directionRaw(), "").replaceAll("\\s+", "");
        for (Year year : usable) {
            var row = entry.history().supplement().annual().stream()
                    .filter(r -> r.path("year").asInt() == year.year() && rowDirection(r).equals(direction)).findFirst().orElse(null);
            if (!shortfalls(row, second).isEmpty()) return false;
        }
        return true;
    }

    /** 1 means unchanged/increased, -1 means explicitly reduced, 0 means insufficient evidence. */
    private static int compareTargetPlan(SourceEntryService.Entry entry, Integer targetYear) {
        if (targetYear == null) return 0;
        var plans = entry.history().planYears().stream()
                .filter(y -> y.year() != null && y.year() <= targetYear)
                .filter(y -> positiveMetric(y.metrics().get("统考计划人数")))
                .sorted(Comparator.comparing(SourceEntryService.YearBlock::year).reversed()).limit(2).toList();
        if (plans.size() != 2 || !plans.get(0).year().equals(targetYear)) return 0;
        return plans.get(0).metrics().get("统考计划人数").numericValue()
                .compareTo(plans.get(1).metrics().get("统考计划人数").numericValue()) >= 0 ? 1 : -1;
    }

    private static List<Year> typicalBenchmarks(List<Year> years) {
        var medians = years.stream().filter(y -> "录取初试中位数".equals(y.admissionMetric())).toList();
        var means = years.stream().filter(y -> "录取初试均分".equals(y.admissionMetric())).toList();
        return medians.size() >= means.size() ? medians : means;
    }
    private static Double baseScore(SourceEntryService.Metric metric) {
        return positiveMetric(metric) && metric.numericValue().doubleValue() <= 500 ? metric.numericValue().doubleValue() : null;
    }
    private static boolean positiveMetric(SourceEntryService.Metric metric) {
        return metric != null && metric.comparable() && metric.numericValue() != null && metric.numericValue().signum() > 0
                && (metric.detail() == null || !metric.detail().hasNonNull("adminCorrection"));
    }
    private static Double score(JsonNode value) {
        return value.isNumber() && value.asDouble() > 0 && value.asDouble() <= 500 ? value.asDouble() : null;
    }
    private static Double total(double[] scores) {
        return scores == null ? null : Math.round(java.util.Arrays.stream(scores).sum() * 10) / 10.0;
    }
    private static Double difference(Double a, Double b) {
        return a == null || b == null ? null : Math.round((a-b)*100)/100.0;
    }
}

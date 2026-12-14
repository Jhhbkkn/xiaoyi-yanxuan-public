package com.xiaoyi.yanxuan;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SourceEntryIntegrationTests {
    @Autowired com.xiaoyi.yanxuan.workspace.ComparisonRefResolver resolver;
    @Autowired com.fasterxml.jackson.databind.ObjectMapper mapper;
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void sourceFixtures() {
        String original = """
                {"采集信息":{"来源":"测试截图资料","采集日期":"2026-11-20","截图文件":"/Users/private/原图01.png",
                  "截图SHA256":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"},
                 "学校":{"学院":[
                  {"名称":"测试学院甲","专业":[{"记录ID":"CONTRACT-A","截图行号":4,"学位类型原文":"专硕",
                    "专业详细信息":{"27拟招生人数":{"合并单元格ID":"PLAN-G"}},
                    "截图跨列原文":[{"字段":["26复试人数"],"原文":"17/待核对"}]}]},
                  {"名称":"测试学院乙","专业":[{"记录ID":"CONTRACT-B","截图行号":8,"学位类型原文":"学硕"}]}]}}
                """;
        jdbc.update("INSERT INTO source_school_record(school_name,original_json,province,city,is_985,is_211,is_double_first_class) VALUES(?,?,?,?,?,?,?)",
                "测试资料院校", original, "测试省", "测试市", false, false, false);
        jdbc.update("INSERT INTO source_college_record(school_name,college_name,campus) VALUES('测试资料院校','测试学院甲','甲校区'),('测试资料院校','测试学院乙','乙校区')");
        jdbc.update("INSERT INTO source_major_record(record_key,school_name,college_name,major_code,major_name,public_subject,subject_json) VALUES(?,?,?,?,?,?,?)",
                "CONTRACT-A", "测试资料院校", "测试学院甲", "081200", "相同专业原文01方向", "11", "{\"代码\":\"408\",\"依据\":\"用户指定补记\",\"标注年份\":2026}");
        jdbc.update("INSERT INTO source_major_record(record_key,school_name,college_name,major_code,major_name,public_subject,subject_json) VALUES(?,?,?,?,?,?,?)",
                "CONTRACT-B", "测试资料院校", "测试学院乙", "081200", "相同专业原文02方向", "22", "{\"代码\":\"808\",\"依据\":\"测试科目标注\",\"标注年份\":2027}");
        jdbc.update("INSERT INTO source_shared_record(school_name,shared_key,field_name,raw_value,scope_description) VALUES('测试资料院校','PLAN-G','27拟招生人数','42','两个方向共同计划')");
        field("CONTRACT-A", "25复试线", "299", null);
        field("CONTRACT-A", "26复试线", "350", null);
        field("CONTRACT-A", "26复录比", "1.272727273", null);
        field("CONTRACT-A", "26复试人数", "17", "待核对");
        field("CONTRACT-A", "26录取人数", "/", null);
        field("CONTRACT-A", "26拟录取均分", "0", "待核对");
        field("CONTRACT-B", "26复试线", "345", null);
        field("CONTRACT-B", "27拟招生人数", "6", null);
        jdbc.update("INSERT INTO source_major_field(record_key,field_name,shared_school,shared_key,detail_json) VALUES('CONTRACT-A','27拟招生人数','测试资料院校','PLAN-G','{}')");
    }

    private void field(String record, String label, String raw, String status) {
        jdbc.update("INSERT INTO source_major_field(record_key,field_name,raw_value,status_text,detail_json) VALUES(?,?,?,?, '{}')", record, label, raw, status);
    }

    @Test
    void assessesCutoffAndAdmissionGapsByYearAndUsesUserConfirmationOnlyWhereAllowed() throws Exception {
        field("CONTRACT-A", "24复试线", "280", null);
        for (int year : new int[]{2024, 2025, 2026}) {
            String raw = "{\"year\":%d,\"cutoff\":%d,\"admittedMean\":%d,\"subjectCutoffs\":{\"英语\":55}}"
                    .formatted(year, year == 2024 ? 280 : year == 2025 ? 299 : 350, year == 2024 ? 300 : year == 2025 ? 321 : 365);
            jdbc.update("INSERT INTO source_annual_supplement(school_name,record_key,admission_year,direction_key,detail_json) VALUES('测试资料院校','CONTRACT-A',?,'',?)",year,raw);
        }
        var scores = new java.util.LinkedHashMap<String,Object>();
        scores.put("scores",java.util.List.of("65","60","100","117"));
        scores.put("examSubjects",java.util.List.of("","英语二","数学二","408"));
        scores.put("targetScores",java.util.List.of("99","99","150","150"));
        var request = new java.util.LinkedHashMap<String,Object>();
        request.put("recordIds",java.util.List.of("CONTRACT-A")); request.put("study",scores); request.put("targetYear",2028);
        String root = "$.data.assessments.CONTRACT-A";
        assess(request).andExpect(status().isOk()).andExpect(jsonPath(root+".band",is("冲刺参考")))
                .andExpect(jsonPath(root+".evidenceLevel",is("分数初筛")))
                .andExpect(jsonPath(root+".verifiedSubjectYears",is(0)))
                .andExpect(jsonPath(root+".mockTotal",is(342.0)))
                .andExpect(jsonPath(root+".years[2].admissionDifference",is(-23.0)))
                .andExpect(jsonPath(root+".years[2].canConfirm",is(true)));
        request.put("confirmedYears", java.util.Map.of("CONTRACT-A",java.util.List.of(2024,2025,2026)));
        assess(request).andExpect(status().isOk()).andExpect(jsonPath(root+".band",is("冲刺参考")))
                .andExpect(jsonPath(root+".evidenceLevel",is("逐科对照")))
                .andExpect(jsonPath(root+".passedYears",is(2))).andExpect(jsonPath(root+".comparableYears",is(3)))
                .andExpect(jsonPath(root+".years[2].confirmedByUser",is(true)));
        scores.put("scores",java.util.List.of("70","70","110","120"));
        assess(request).andExpect(status().isOk()).andExpect(jsonPath(root+".band",is("稳妥参考")));
        scores.put("scores",java.util.List.of("80","45","113","120"));
        assess(request).andExpect(status().isOk()).andExpect(jsonPath(root+".band",is("冲刺参考")))
                .andExpect(jsonPath(root+".passedYears",is(0))).andExpect(jsonPath(root+".years[2].subjectShortfalls",hasItem(containsString("英语差 10"))));
        scores.remove("scores");
        assess(request).andExpect(status().isOk()).andExpect(jsonPath(root+".band",is("待评估")))
                .andExpect(jsonPath(root+".mockTotal").isEmpty());
    }

    private org.springframework.test.web.servlet.ResultActions assess(Object request) throws Exception {
        return mvc.perform(post("/api/universities/source-records/selection-assessment").contentType("application/json")
                .content(mapper.writeValueAsBytes(request)));
    }

    @Test
    void safetyBandUsesHistoricalReserveAndTheLowerMockAndRespectsKnownPlanReductions() throws Exception {
        jdbc.update("UPDATE source_major_record SET major_name='计算机技术（全日制）' WHERE record_key='CONTRACT-A'");
        field("CONTRACT-A", "24复试线", "290", null);
        field("CONTRACT-A", "26统考计划人数", "20", null);
        field("CONTRACT-A", "27统考计划人数", "22", null);
        for (int year : new int[]{2024,2025,2026}) {
            int cutoff = year == 2024 ? 290 : year == 2025 ? 299 : 350;
            var row = java.util.Map.of("year",year,"cutoff",cutoff,"admittedMean",cutoff + 10,
                    "subjectCutoffs",java.util.Map.of("英语",45,"政治",45,"业务课一",65,"业务课二",65),
                    "subjects",java.util.List.of(java.util.Map.of("code","101"),java.util.Map.of("code","204"),
                                                java.util.Map.of("code","302"),java.util.Map.of("code","408")));
            jdbc.update("INSERT INTO source_annual_supplement(school_name,record_key,admission_year,direction_key,detail_json) VALUES('测试资料院校','CONTRACT-A',?,'',?)",
                    year,mapper.writeValueAsString(row));
        }
        var scores = new java.util.LinkedHashMap<String,Object>();
        scores.put("scores",java.util.List.of("80","80","125","105"));
        scores.put("examSubjects",java.util.List.of("","英语二","数学二","408"));
        scores.put("studyMode","全日制");
        var request = java.util.Map.of("recordIds",java.util.List.of("CONTRACT-A"),"study",scores,"targetYear",2027);
        String band = "$.data.assessments.CONTRACT-A.band";
        assess(request).andExpect(status().isOk()).andExpect(jsonPath(band,is("稳妥参考")));
        scores.put("scores",java.util.List.of("80","80","130","130"));
        assess(request).andExpect(status().isOk()).andExpect(jsonPath(band,is("保底参考")));
        scores.put("secondMockScores",java.util.List.of("80","80","128","125"));
        assess(request).andExpect(status().isOk()).andExpect(jsonPath(band,is("保底参考")));
        scores.put("secondMockScores",java.util.List.of("70","70","125","125"));
        assess(request).andExpect(status().isOk()).andExpect(jsonPath(band,is("稳妥参考")));
        scores.put("secondMockScores",java.util.List.of("80","80","128","125"));
        jdbc.update("UPDATE source_major_field SET raw_value='18' WHERE record_key='CONTRACT-A' AND field_name='27统考计划人数'");
        assess(request).andExpect(status().isOk()).andExpect(jsonPath(band,is("稳妥参考")));
    }

    @Test
    void subjectMismatchAndLegacyOnlyRecordsRemainExcludedInScoreScreening() throws Exception {
        // CONTRACT-A has 25/26 legacy screenshot cutoffs in source_major_field, but only 2025 supplement (wrong paper).
        // Under Data Mode B, 2024 and 2026 must NOT fall back to legacy screenshot fields.
        var wrongPaper = "{\"year\":2025,\"cutoff\":299,\"subjects\":[{\"code\":\"101\"},{\"code\":\"201\"},{\"code\":\"301\"},{\"code\":\"408\"}]}";
        jdbc.update("INSERT INTO source_annual_supplement(school_name,record_key,admission_year,direction_key,detail_json) VALUES('测试资料院校','CONTRACT-A',2025,'',?)", wrongPaper);
        var study = java.util.Map.of("scores", java.util.List.of("70", "70", "110", "120"),
                "examSubjects", java.util.List.of("", "英语二", "数学二", "408"));
        var request = java.util.Map.of("recordIds", java.util.List.of("CONTRACT-A", "CONTRACT-B"), "targetYear", 2028, "study", study,
                "confirmedYears", java.util.Map.of("CONTRACT-A", java.util.List.of(2025, 2026)));
        String rootA = "$.data.assessments.CONTRACT-A";
        String rootB = "$.data.assessments.CONTRACT-B";
        assess(request).andExpect(status().isOk())
                .andExpect(jsonPath(rootA + ".band", is("待评估")))
                .andExpect(jsonPath(rootA + ".comparableYears", is(0)))
                .andExpect(jsonPath(rootA + ".years[0].scopeNote", containsString("暂无该年度新版资料")))
                .andExpect(jsonPath(rootA + ".years[1].scopeNote", containsString("不一致")))
                .andExpect(jsonPath(rootA + ".years[2].scopeNote", containsString("暂无该年度新版资料")))
                // CONTRACT-B has legacy 26复试线=345 only and zero supplement rows -> must stay 待评估.
                .andExpect(jsonPath(rootB + ".band", is("待评估")))
                .andExpect(jsonPath(rootB + ".comparableYears", is(0)))
                .andExpect(jsonPath(rootB + ".reason", containsString("暂无近三年")));
    }

    @Test
    void defaultPolicyKeepsHistoricalOnlyMajorsAndArchiveOnlyYears() throws Exception {
        field("CONTRACT-A", "24复试线", "280", null);
        jdbc.update("DELETE FROM source_major_field WHERE record_key='CONTRACT-A' AND field_name LIKE '26%'");
        mvc.perform(get("/api/workspace/meta")).andExpect(status().isOk()).andExpect(jsonPath("$.data.minDataYear",is(2000)));
        org.junit.jupiter.api.Assertions.assertEquals(2025,resolver.resolve(java.util.List.of("CONTRACT-A")).get("CONTRACT-A").dataYear());
        String archive = "{\"annual\":[{\"recordId\":\"CONTRACT-B\",\"year\":2023,\"raw\":\"旧年度\"}],\"rules\":[],\"finance\":[]}";
        jdbc.update("INSERT INTO school_reference_archive(document_path,media_type,content,content_sha256) VALUES(?,?,?,?)", "各校/测试资料院校/资料.json", "application/json",archive,"b".repeat(64));
        mvc.perform(get("/api/universities/source-records/entries/CONTRACT-A"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.availability.admissionYears",hasItem(2023)))
                .andExpect(jsonPath("$.data.entries[0].history.missingAdmissionYears",hasItem(2023)));
    }

    @Test
    void historyPreservesAllYearsDirectionsAndMissingYearsWithoutMixingColleges() throws Exception {
        String row = "{\"recordId\":\"CONTRACT-A\",\"year\":2024,\"direction\":\"方向一\",\"cutoff\":280,\"plan\":0,\"raw\":\"历史原文\"}";
        jdbc.update("INSERT INTO source_annual_supplement(school_name,record_key,admission_year,direction_key,detail_json) VALUES('测试资料院校','CONTRACT-A',2024,'一',?)",row);
        jdbc.update("INSERT INTO source_annual_supplement(school_name,record_key,admission_year,direction_key,detail_json) VALUES('测试资料院校','CONTRACT-A',2024,'二',?)",row.replace("方向一","方向二"));
        mvc.perform(get("/api/universities/source-records/entries/CONTRACT-A"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.entries[0].history.recordedAdmissionYears",contains(2024,2025,2026)))
                .andExpect(jsonPath("$.data.entries[0].history.recordedPlanYears",contains(2024,2027)))
                .andExpect(jsonPath("$.data.entries[0].history.recordedFields.25复试线.raw",is("299")))
                .andExpect(jsonPath("$.data.entries[0].history.supplement.annual",hasSize(2)))
                .andExpect(jsonPath("$.data.entries[0].history.supplement.annual[0].plan",is(0)))
                .andExpect(jsonPath("$.data.entries[0].history.missingFieldsByYear.2025",hasItem("录取人数")));
        mvc.perform(get("/api/universities/source-records/entries/CONTRACT-B"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.entries[0].history.recordedAdmissionYears",contains(2026)))
                .andExpect(jsonPath("$.data.entries[0].history.missingAdmissionYears",contains(2024,2025)))
                .andExpect(jsonPath("$.data.entries[0].history.supplement.annual",hasSize(0)));
    }

    @Test
    void healthChecksStorageAndIdentifiesAnEphemeralTestDatabase() throws Exception {
        mvc.perform(get("/api/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.database.connection", is("UP")))
                .andExpect(jsonPath("$.data.database.storage", is("H2_MEMORY")))
                .andExpect(jsonPath("$.data.database.persistent", is(false)));
    }

    @Test
    void availabilityReportsAllCollectedYearsAndRejectsInventedYears() throws Exception {
        mvc.perform(get("/api/universities/source-records/availability"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.dataYear", is(2026)))
                .andExpect(jsonPath("$.data.planYear", is(2027))).andExpect(jsonPath("$.data.historicalTrendAvailable", is(true)));
        for (String year : new String[]{"2028", "not-a-year"}) {
            mvc.perform(get("/api/universities/source-records/entries/CONTRACT-A").param("dataYear", year))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.success", is(false)));
        }
        mvc.perform(get("/api/universities/source-records/entries/CONTRACT-A").param("dataYear", "2025"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.entries[0].admissionData.year", is(2025)))
                .andExpect(jsonPath("$.data.entries[0].admissionData.metrics.复试线.raw", is("299")));
        mvc.perform(get("/api/universities/source-records/entries/CONTRACT-A").param("planYear", "2028"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void exactRecordContextPreservesIdentityProvenanceAndSeparateYears() throws Exception {
        String body = mvc.perform(get("/api/universities/source-records/entries/CONTRACT-A").param("targetYear", "2028"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.entries.length()", is(1)))
                .andExpect(jsonPath("$.data.entries[0].identity.recordId", is("CONTRACT-A")))
                .andExpect(jsonPath("$.data.entries[0].identity.college", is("测试学院甲")))
                .andExpect(jsonPath("$.data.entries[0].identity.campus", is("甲校区")))
                .andExpect(jsonPath("$.data.entries[0].identity.majorCode", is("081200")))
                .andExpect(jsonPath("$.data.entries[0].identity.directionRaw", nullValue()))
                .andExpect(jsonPath("$.data.entries[0].identity.degreeTypeRaw", is("专硕")))
                .andExpect(jsonPath("$.data.entries[0].identity.studyModeRaw", nullValue()))
                .andExpect(jsonPath("$.data.entries[0].admissionData.year", is(2026)))
                .andExpect(jsonPath("$.data.entries[0].enrollmentPlan.year", is(2027)))
                .andExpect(jsonPath("$.data.entries[0].subjects.publicCombinationRaw", is("11")))
                .andExpect(jsonPath("$.data.entries[0].provenance.screenshots[0].filename", is("原图01.png")))
                .andExpect(jsonPath("$.data.entries[0].provenance.snapshotSha256", matchesPattern("[a-f0-9]{64}")))
                .andExpect(jsonPath("$.data.entries[0].provenance.screenshotRow", is(4)))
                .andExpect(jsonPath("$.data.entries[0].missingFields", hasItem("identity.directionRaw")))
                .andExpect(jsonPath("$.data.entries[0].warnings", hasItem(containsString("目标年份"))))
                .andReturn().getResponse().getContentAsString();
        assertFalse(body.contains("/Users/private"));
        assertTrue(body.contains("299"));
        assertTrue(body.contains("2025"));
    }

    @Test
    void sharedPendingMissingAndZeroValuesCannotBecomeIndependentNumbers() throws Exception {
        mvc.perform(get("/api/universities/source-records/entries/CONTRACT-A"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.entries[0].enrollmentPlan.metrics['拟招生人数'].raw", is("42")))
                .andExpect(jsonPath("$.data.entries[0].enrollmentPlan.metrics['拟招生人数'].sharedKey", is("PLAN-G")))
                .andExpect(jsonPath("$.data.entries[0].enrollmentPlan.metrics['拟招生人数'].sharedScope", is("两个方向共同计划")))
                .andExpect(jsonPath("$.data.entries[0].enrollmentPlan.metrics['拟招生人数'].numericValue", nullValue()))
                .andExpect(jsonPath("$.data.entries[0].enrollmentPlan.metrics['拟招生人数'].comparable", is(false)))
                .andExpect(jsonPath("$.data.entries[0].enrollmentPlan.metrics['统考计划人数'].availability", is("MISSING")))
                .andExpect(jsonPath("$.data.entries[0].enrollmentPlan.metrics['推免人数'].numericValue", nullValue()))
                .andExpect(jsonPath("$.data.entries[0].admissionData.metrics['复试人数'].comparable", is(false)))
                .andExpect(jsonPath("$.data.entries[0].admissionData.metrics['录取人数'].raw", is("/")))
                .andExpect(jsonPath("$.data.entries[0].admissionData.metrics['录取人数'].availability", is("MISSING")))
                .andExpect(jsonPath("$.data.entries[0].admissionData.metrics['拟录取均分'].availability", is("RECORDED_ZERO")))
                .andExpect(jsonPath("$.data.entries[0].admissionData.metrics['拟录取均分'].numericValue", nullValue()))
                .andExpect(jsonPath("$.data.entries[0].admissionData.metrics['复录比'].raw", is("1.272727273")))
                .andExpect(jsonPath("$.data.entries[0].admissionData.metrics['复录比'].numericValue", is(1.272727273)));
    }

    @Test
    void sameCodeDifferentCollegesRemainSeparateAndComparabilityWarningsAreExplicit() throws Exception {
        mvc.perform(get("/api/universities/source-records/entry-context").param("recordIds", "CONTRACT-A,CONTRACT-B"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.entries.length()", is(2)))
                .andExpect(jsonPath("$.data.entries[0].identity.campus", is("甲校区")))
                .andExpect(jsonPath("$.data.entries[1].identity.campus", is("乙校区")))
                .andExpect(jsonPath("$.data.comparabilityWarnings", hasItem(containsString("考试科目组合"))))
                .andExpect(jsonPath("$.data.comparabilityWarnings", hasItem(containsString("学位类型不同"))))
                .andExpect(jsonPath("$.data.comparabilityWarnings", hasItem(containsString("共同招生计划"))));
    }

    @Test
    void searchFiltersBeforePaginationAndEscapesWildcardInput() throws Exception {
        mvc.perform(get("/api/universities/source-records/entries").param("school", "测试资料院校").param("size", "1").param("page", "2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.page.total", is(2)))
                .andExpect(jsonPath("$.data.page.records[0].identity.recordId", is("CONTRACT-B")));
        mvc.perform(get("/api/universities/source-records/entries").param("subject", "408"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.page.total", is(1)))
                .andExpect(jsonPath("$.data.page.records[0].identity.recordId", is("CONTRACT-A")));
        mvc.perform(get("/api/universities/source-records/entries").param("campus", "乙校区"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.page.total", is(1)));
        mvc.perform(get("/api/universities/source-records/entries").param("keyword", "%"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.page.total", is(0)));
    }

    @Test
    void invalidBatchesAndMissingRecordsFailRatherThanReturnPartialContext() throws Exception {
        mvc.perform(get("/api/universities/source-records/entry-context")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/universities/source-records/entry-context").param("recordIds", "CONTRACT-A,CONTRACT-A"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/universities/source-records/entry-context").param("recordIds", "CONTRACT-A,DOES-NOT-EXIST"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/universities/source-records/entry-context").param("recordIds", java.util.stream.IntStream.range(0,21).mapToObj(i -> "ID-"+i).collect(java.util.stream.Collectors.joining(","))))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/universities/source-records/entries").param("size", "51"))
                .andExpect(status().isBadRequest());
    }
}

package com.xiaoyi.yanxuan;

import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
class SchoolSupplementIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper mapper;

    @Test
    void archiveDocumentsRequireAdministratorAccess() throws Exception {
        var documents = java.util.List.of("学校总览.html", "各校/测试学校/浏览.html", "各校/测试学校/资料.json");
        for (String document : documents) {
            String body = document.endsWith(".json") ? "{}" : "<p>归档测试</p>";
            jdbc.update("INSERT INTO school_reference_archive(document_path,media_type,content,content_sha256) VALUES(?,?,?,?)",
                    document, "test", body, "a".repeat(64));
            String path = "/api/universities/reference-archive/" + document;
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).with(user("reader").roles("USER"))).andExpect(status().isForbidden());
            mvc.perform(get(path).with(user("administrator").roles("ADMIN"))).andExpect(status().isOk()).andExpect(content().string(body));
        }
    }

    @Test
    void selectedMajorReceivesOnlyItsAnnualRowsRulesAndCampusFinance() throws Exception {
        jdbc.update("INSERT INTO source_school_record(school_name,original_json) VALUES ('华北电力大学','{}'),('其他学校','{}')");
        jdbc.update("INSERT INTO source_college_record(school_name,college_name) VALUES ('华北电力大学','计算机系'),('华北电力大学','控制与计算机工程学院'),('其他学校','计算机系')");
        jdbc.update("""
                INSERT INTO source_major_record(record_key,school_name,college_name,major_name,major_code) VALUES
                ('BD','华北电力大学','计算机系','计算机技术','085404'),
                ('BJ','华北电力大学','控制与计算机工程学院','计算机技术','085404'),
                ('OTHER','其他学校','计算机系','计算机技术','085404')
                """);
        jdbc.update("INSERT INTO source_annual_supplement VALUES ('华北电力大学','BD',2026,'01',?)",
                "{\"recordId\":\"BD\",\"year\":2026,\"direction\":\"01\"}");
        jdbc.update("INSERT INTO source_annual_supplement VALUES ('华北电力大学','BD',2026,'02',?)",
                "{\"recordId\":\"BD\",\"year\":2026,\"direction\":\"02\"}");
        jdbc.update("INSERT INTO source_annual_supplement VALUES ('华北电力大学','BJ',2026,'',?)",
                "{\"recordId\":\"BJ\",\"year\":2026}");
        jdbc.update("INSERT INTO source_scoped_retest_supplement VALUES ('华北电力大学','BD-major',NULL,NULL,?)",
                "{\"scopeRaw\":\"085404 计算机技术\",\"sourceChapter\":\"华北电力大学（保定）\"}");
        jdbc.update("INSERT INTO source_scoped_retest_supplement VALUES ('华北电力大学','BJ-wide',NULL,2026,?)",
                "{\"sourceChapter\":\"华北电力大学（北京）\"}");
        jdbc.update("INSERT INTO source_scoped_retest_supplement VALUES ('华北电力大学','BD-other',NULL,2026,?)",
                "{\"scopeRaw\":\"081200 计算机科学与技术\",\"sourceChapter\":\"华北电力大学（保定）\"}");
        jdbc.update("INSERT INTO source_finance_supplement VALUES ('华北电力大学','BD',NULL,?),('华北电力大学','BJ',NULL,?)",
                "{\"sourceChapter\":\"华北电力大学（保定）\"}", "{\"sourceChapter\":\"华北电力大学（北京）\"}");

        mvc.perform(get("/api/universities/source-records/华北电力大学/supplement").param("recordId","BD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.annual.length()",is(2)))
                .andExpect(jsonPath("$.data.annual[1].direction",is("02")))
                .andExpect(jsonPath("$.data.rules.length()",is(1)))
                .andExpect(jsonPath("$.data.rules[0].scopeRaw",is("085404 计算机技术")))
                .andExpect(jsonPath("$.data.finance.length()",is(1)))
                .andExpect(jsonPath("$.data.finance[0].sourceChapter",is("华北电力大学（保定）")));
        mvc.perform(get("/api/universities/source-records/华北电力大学/supplement").param("recordId","OTHER"))
                .andExpect(status().isNotFound());
    }
    @Test
    void transferEvidenceIsFilteredByMajorAndKeepsAnnualFirstChoiceScores() throws Exception {
        jdbc.update("INSERT INTO source_school_record(school_name,original_json) VALUES ('调剂测试学校','{}')");
        jdbc.update("INSERT INTO source_college_record(school_name,college_name) VALUES ('调剂测试学校','计算机学院')");
        jdbc.update("INSERT INTO source_major_record(record_key,school_name,college_name,major_name,major_code) VALUES ('T-A','调剂测试学校','计算机学院','计算机科学与技术','081200')");
        String archive = """
                {"annual":[{"recordId":"T-A","year":2026,"admittedRaw":"5","admittedMean":293.4,
                  "admissionBreakdown":{"firstChoiceRaw":"5","transferRaw":"24","totalRaw":"29"}}],
                 "transferAdmissions":[{"id":"a","recordId":"T-A","year":2026,"admittedRaw":"24","admittedMean":299},
                  {"id":"b","recordId":"T-B","year":2026,"admittedRaw":"10"},
                  {"id":"u","recordId":null,"raw":"院校范围，待确认"}]}
                """;
        jdbc.update("INSERT INTO school_reference_archive(document_path,media_type,content,content_sha256) VALUES (?,?,?,?)",
                "各校/调剂测试学校/资料.json", "application/json", archive, "b".repeat(64));
        mvc.perform(get("/api/universities/source-records/调剂测试学校/supplement").param("recordId","T-A"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.annual[0].admittedRaw",is("5")))
                .andExpect(jsonPath("$.data.annual[0].admittedMean",is(293.4)))
                .andExpect(jsonPath("$.data.annual[0].admissionBreakdown.totalRaw",is("29")))
                .andExpect(jsonPath("$.data.transfers.length()",is(2)))
                .andExpect(jsonPath("$.data.transfers[0].admittedMean",is(299)))
                .andExpect(jsonPath("$.data.transfers[1].id",is("u")));
    }

}

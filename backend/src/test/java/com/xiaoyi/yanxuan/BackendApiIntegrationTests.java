package com.xiaoyi.yanxuan;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BackendApiIntegrationTests {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    @BeforeEach
    void createTestFixtures() {
        jdbcTemplate.update("INSERT INTO university (id, code, name, province, city) VALUES (1, 'TEST', '测试院校', '测试省', '测试市')");
        jdbcTemplate.update("INSERT INTO admission_offering (id, record_key, university_id, admission_year, major_name) VALUES (1, 'TEST-OFFERING', 1, 2026, '测试专业')");
        jdbcTemplate.update("INSERT INTO source_document (source_key, university_id, title, url) VALUES ('TEST-SOURCE', 1, '测试来源', 'https://example.com')");
        jdbcTemplate.update("INSERT INTO admission_annual_record (record_key, university_id, admission_year, scope_level, source_key) VALUES ('TEST-ANNUAL', 1, 2026, '学院层级', 'TEST-SOURCE')");
    }

    @Test
    void migrationsContainAuditedDataVolumes() {
        assertCount("university", 1);
        assertCount("admission_offering", 1);
        assertCount("admission_annual_record", 1);
        assertCount("source_document", 1);
    }

    @Test
    void legacyV1EndpointsAreDisabledByDefaultWhileTablesRemainIntact() throws Exception {
        mockMvc.perform(get("/api/universities").param("page", "1").param("size", "10"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admission-offerings").param("universityId", "1").param("year", "2027"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void registrationIssuesTokenAndUserCannotUseAdminApi() throws Exception {
        String body = """
                {"identity":"api-test@example.com","password":"Passw0rd!"}
                """;
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identity\":\"api-test@example.com\",\"password\":\"Passw0rd!\",\"role\":\"USER\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.tokenType", is("Bearer")))
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identity\":\"api-test@example.com\",\"password\":\"Passw0rd!\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
        JsonNode json = objectMapper.readTree(response);
        String token = json.path("data").path("accessToken").asText();

        mockMvc.perform(post("/api/favorites/1").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/favorites").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/universities").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/admission-offerings").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/admin/operations/overview")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void favoritesRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/favorites")).andExpect(status().isUnauthorized());
    }

    @Test
    void legacyAnnualRecordsEndpointIsDisabledByDefault() throws Exception {
        mockMvc.perform(get("/api/universities/1/annual-records").param("size", "1"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void sourceRecordsKeepSharedScopeAndNulls() throws Exception {
        jdbcTemplate.update("INSERT INTO source_school_record (school_name, original_json) VALUES (?, ?)", "测试学校", "{}");
        jdbcTemplate.update("INSERT INTO source_college_record (school_name, college_name) VALUES (?, ?)", "测试学校", "测试学院");
        jdbcTemplate.update("INSERT INTO source_major_record (record_key,school_name,college_name,major_code,major_name,public_subject,subject_json) VALUES (?,?,?,?,?,?,?)", "TEST-RAW", "测试学校", "测试学院", "085404", "计算机技术", "11", "{\"代码\":\"408\"}");
        jdbcTemplate.update("INSERT INTO source_shared_record (school_name,shared_key,field_name,raw_value,scope_description) VALUES (?,?,?,?,?)", "测试学校", "GROUP", "27拟招生人数", "115", "两个方向共用");
        jdbcTemplate.update("INSERT INTO source_major_field (record_key,field_name,raw_value,shared_school,shared_key,detail_json) VALUES (?,?,?,?,?,?)", "TEST-RAW", "27拟招生人数", null, "测试学校", "GROUP", "{}");
        jdbcTemplate.update("INSERT INTO source_major_field (record_key,field_name,raw_value,detail_json) VALUES (?,?,?,?)", "TEST-RAW", "26复试线", null, "{}");
        mockMvc.perform(get("/api/universities/source-records"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].name", is("测试学校")))
                .andExpect(jsonPath("$.data[0].colleges[0].majors[0].subject", is("408")))
                .andExpect(jsonPath("$.data[0].colleges[0].majors[0].fields['27拟招生人数'].raw", is("115")))
                .andExpect(jsonPath("$.data[0].colleges[0].majors[0].fields['27拟招生人数'].shared", is("两个方向共用")))
                .andExpect(jsonPath("$.data[0].colleges[0].majors[0].fields['26复试线'].raw").doesNotExist());
    }

    @Test
    void sourceSchoolPageFiltersAndPaginatesWithoutAssuming985() throws Exception {
        jdbcTemplate.update("INSERT INTO source_school_record (school_name, original_json, province, city, is_985) VALUES (?,?,?,?,?)", "北京甲大学", "{}", "北京", "北京", true);
        jdbcTemplate.update("INSERT INTO source_school_record (school_name, original_json, province, city, is_985) VALUES (?,?,?,?,?)", "北京乙大学", "{}", "北京", "北京", false);
        jdbcTemplate.update("INSERT INTO source_school_record (school_name, original_json, province, city, is_985) VALUES (?,?,?,?,?)", "上海大学", "{}", "上海", "上海", false);
        mockMvc.perform(get("/api/universities/source-records/page").param("province", "北京").param("keyword", "大学").param("size", "1").param("page", "2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total", is(2)))
                .andExpect(jsonPath("$.data.pages", is(2))).andExpect(jsonPath("$.data.records.length()", is(1)));
        mockMvc.perform(get("/api/universities/source-records/page").param("keyword", "上海"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total", is(1)))
                .andExpect(jsonPath("$.data.records[0].is985", is(false)));
        mockMvc.perform(get("/api/universities/source-records/page").param("keyword", "%"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total", is(0)));
        mockMvc.perform(get("/api/universities/source-records/provinces"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()", is(2)));
    }

    @Test
    void sourceSchoolNamesUseFullPinyinBeforePagination() throws Exception {
        for (String name : java.util.List.of("重庆大学", "清华大学", "暨南大学", "厦门大学",
                "西安大学", "长安大学", "北京大学", "安徽大学")) {
            jdbcTemplate.update("INSERT INTO source_school_record (school_name,original_json,province,is_211) VALUES (?,?,?,?)",
                    name, "{}", "测试地区", true);
        }
        mockMvc.perform(get("/api/universities/source-records/page").param("size", "3"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total", is(8)))
                .andExpect(jsonPath("$.data.records[0].name", is("安徽大学")))
                .andExpect(jsonPath("$.data.records[1].name", is("北京大学")))
                .andExpect(jsonPath("$.data.records[2].name", is("长安大学")));
        mockMvc.perform(get("/api/universities/source-records/page").param("page", "2").param("size", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[0].name", is("重庆大学")))
                .andExpect(jsonPath("$.data.records[1].name", is("暨南大学")))
                .andExpect(jsonPath("$.data.records[2].name", is("清华大学")));
        mockMvc.perform(get("/api/universities/source-records/page").param("page", "3").param("size", "3").param("sort", "majors"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[0].name", is("厦门大学")))
                .andExpect(jsonPath("$.data.records[1].name", is("西安大学")));
        mockMvc.perform(get("/api/universities/source-records/page").param("category", "211").param("keyword", "南"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total", is(1)))
                .andExpect(jsonPath("$.data.records[0].name", is("暨南大学")));
        mockMvc.perform(get("/api/universities/source-records/page").param("page", "2147483647"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.records.length()", is(0)));
    }

    @Test
    void source211ClassificationCampusAndPendingFields() throws Exception {
        jdbcTemplate.update("INSERT INTO source_school_record (school_name,original_json,province,is_985,is_211) VALUES (?,?,?,?,?)",
                "测试985", "{}", "北京", true, true);
        String original = """
                {"待核对":["待核对说明"],"学校":{"学院":[{"专业":[{"记录ID":"TEST-211","截图跨列原文":[{"字段":["26复试人数","26录取人数"],"原文":"0"}]}]}]}}
                """;
        jdbcTemplate.update("INSERT INTO source_school_record (school_name,original_json,province,is_985,is_211) VALUES (?,?,?,?,?)",
                "测试211", original, "天津", false, true);
        jdbcTemplate.update("INSERT INTO source_college_record (school_name,college_name,campus) VALUES (?,?,?)",
                "测试211", "测试学院", "测试校区");
        jdbcTemplate.update("INSERT INTO source_major_record (record_key,school_name,college_name,major_name,subject_json) VALUES (?,?,?,?,?)",
                "TEST-211", "测试211", "测试学院", "测试专业", "{\"名称原文\":\"机器学习\",\"待核对\":true}");
        jdbcTemplate.update("INSERT INTO source_major_field (record_key,field_name,raw_value,status_text,detail_json) VALUES (?,?,?,?,?)",
                "TEST-211", "26复试线", "10", "截图口径待核对", "{}");
        mockMvc.perform(get("/api/universities/source-records/page").param("category", "211").param("province", "天津"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total", is(1)))
                .andExpect(jsonPath("$.data.records[0].is211", is(true)))
                .andExpect(jsonPath("$.data.records[0].is985", is(false)));
        mockMvc.perform(get("/api/universities/source-records/page").param("category", "985"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total", is(1)));
        mockMvc.perform(get("/api/universities/source-records"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].reviewNotes[0]", is("待核对说明")))
                .andExpect(jsonPath("$.data[0].colleges[0].campus", is("测试校区")))
                .andExpect(jsonPath("$.data[0].colleges[0].majors[0].subjectPending", is(true)))
                .andExpect(jsonPath("$.data[0].colleges[0].majors[0].crossFields[0].raw", is("0")))
                .andExpect(jsonPath("$.data[0].colleges[0].majors[0].fields['26复试线'].status", is("截图口径待核对")));
    }

    @Test
    void phoneRegistrationAndPasswordValidation() throws Exception {
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"identity\":\"13812345678\",\"password\":\"Study123!\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"identity\":\"13812345678\",\"password\":\"Study123!\",\"role\":\"USER\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.user.roles[0]", is("USER")));
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"identity\":\"13812345678\",\"password\":\"Study123!\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"identity\":\"13912345678\",\"password\":\"onlyletters\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void administratorMustAuthenticateAndHaveAdminRole() throws Exception {
        jdbcTemplate.update("INSERT INTO app_user (id,username,email,password_hash,enabled) VALUES (?,?,?,?,?)", 990L, "admin_test", "admin-test@example.com", passwordEncoder.encode("AdminPass123!"), true);
        jdbcTemplate.update("INSERT INTO user_role (user_id,role_id) SELECT ?,id FROM role WHERE code='ADMIN'", 990L);
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"identity\":\"admin_test\",\"password\":\"AdminPass123!\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.user.roles[0]", is("ADMIN")))
                .andReturn().getResponse().getContentAsString();
        String token = objectMapper.readTree(response).path("data").path("accessToken").asText();
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.roles[0]", is("ADMIN")));
        mockMvc.perform(get("/api/admin/operations/overview").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/admin/universities").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"identity\":\"admin_test\",\"password\":\"wrong\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isUnauthorized());
    }

    private void assertCount(String table, int expected) {
        Integer actual = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
        org.junit.jupiter.api.Assertions.assertEquals(expected, actual);
    }
}

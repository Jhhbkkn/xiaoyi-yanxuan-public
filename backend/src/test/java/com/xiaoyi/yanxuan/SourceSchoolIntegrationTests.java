package com.xiaoyi.yanxuan;

import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.hasItems;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
class SourceSchoolIntegrationTests {
    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbc;

    @Test
    void doubleNonAndDoubleFirstClassAreOverlappingFilters() throws Exception {
        school("测试985", true, true, true, "北京", "{}");
        school("测试211", false, true, true, "江苏", "{}");
        school("测试双一流", false, false, true, "江苏", "{}");
        school("测试普通", false, false, false, "江苏", "{}");
        mockMvc.perform(get("/api/universities/source-records/page").param("category", "double-non"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total", is(2)));
        mockMvc.perform(get("/api/universities/source-records/page").param("category", "double-first-class"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total", is(3)));
        mockMvc.perform(get("/api/universities/source-records/page").param("category", "double-first-class")
                        .param("province", "江苏").param("keyword", "双一流"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total", is(1)))
                .andExpect(jsonPath("$.data.records[0].is985", is(false)))
                .andExpect(jsonPath("$.data.records[0].is211", is(false)))
                .andExpect(jsonPath("$.data.records[0].isDoubleFirstClass", is(true)));
    }

    @Test
    void detailPreservesStructuredScoresRawCodeSubjectYearAndCrossColumnScope() throws Exception {
        String original = """
                {"双一流核查":{"建设学科":["测试学科"]},"待核对":["代码待核对"],
                 "原图跨列合并区域":[{"字段":["26复试人数","26录取人数"],"原文":"/","适用记录ID":["TEST-DETAIL"],"说明":"同一合并区域"}],
                 "学校":{"学院":[{"专业":[{"记录ID":"TEST-DETAIL","专业代码原文":"95136"}]}]}}
                """;
        school("测试详情", false, false, true, "江苏", original);
        // A malformed snapshot in another school must not break or appear in a single-school response.
        school("其他学校", false, false, false, "北京", "not-json");
        jdbc.update("INSERT INTO source_college_record (school_name,college_name) VALUES (?,?)", "测试详情", "测试学院");
        jdbc.update("INSERT INTO source_major_record (record_key,school_name,college_name,major_name,subject_json) VALUES (?,?,?,?,?)",
                "TEST-DETAIL", "测试详情", "测试学院", "测试方向", "{\"代码\":\"306\",\"依据\":\"截图备注\",\"标注年份\":2027}");
        jdbc.update("INSERT INTO source_major_field (record_key,field_name,raw_value,status_text,detail_json) VALUES (?,?,?,?,?)",
                "TEST-DETAIL", "26进复单科及总分均分", "53/61/211/0/325", "原表三科成绩及占位列",
                "{\"单科及总分\":{\"政治\":53,\"英语\":61,\"临床医学综合能力\":211,\"原表第四列占位\":0,\"总分\":325}}");
        jdbc.update("INSERT INTO source_shared_record (school_name,shared_key,field_name,raw_value,scope_description) VALUES (?,?,?,?,?)",
                "测试详情", "TEST-G", "26复试人数", "201", "全校专业复试人数");
        jdbc.update("INSERT INTO source_major_field (record_key,field_name,shared_school,shared_key,detail_json) VALUES (?,?,?,?,?)",
                "TEST-DETAIL", "26复试人数", "测试详情", "TEST-G", "{}");
        mockMvc.perform(get("/api/universities/source-records/{name}", "测试详情"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.name", is("测试详情")))
                .andExpect(jsonPath("$.data.firstClassSubjects[0]", is("测试学科")))
                .andExpect(jsonPath("$.data.colleges.length()", is(1)))
                .andExpect(jsonPath("$.data.colleges[0].majors[0].codeRaw", is("95136")))
                .andExpect(jsonPath("$.data.colleges[0].majors[0].subjectYear", is(2027)))
                .andExpect(jsonPath("$.data.colleges[0].majors[0].crossFields[0].description", is("同一合并区域")))
                .andExpect(jsonPath("$.data.colleges[0].majors[0].fields['26进复单科及总分均分'].detail['单科及总分']['临床医学综合能力']", is(211)))
                .andExpect(jsonPath("$.data.colleges[0].majors[0].fields['26复试人数'].raw", is("201")))
                .andExpect(jsonPath("$.data.colleges[0].majors[0].fields['26复试人数'].shared", is("全校专业复试人数")));
    }

    @Test
    void missingSchoolReturns404() throws Exception {
        mockMvc.perform(get("/api/universities/source-records/{name}", "不存在的学校"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.success", is(false)));
    }

    @Test
    void majorChoicesCoverSourcesGroupDirectionsAndKeepOriginalNamesSearchable() throws Exception {
        school("选项测试", false, false, false, "上海", "{}");
        jdbc.update("INSERT INTO source_college_record (school_name,college_name) VALUES (?,?)", "选项测试", "测试学院");
        String[][] majors = {
                {"OPTIONS-1", "计算机科学与技术", "081200"},
                {"OPTIONS-2", "计算机科学与技术02计算机视觉", "081200"},
                {"OPTIONS-3", "大数据技术与工程（中外合作）", "085411"},
                {"OPTIONS-4", "大数据技术与工程", "085411"},
                {"OPTIONS-5", "电子信息（计算机技术）", "085400"},
                {"OPTIONS-6", "人工智能(佛山)", "085410"},
                {"OPTIONS-7", "人工智能科学与工程", "140500"},
                {"OPTIONS-8", "特殊交叉学科", "999999"},
        };
        for (String[] major : majors) jdbc.update("""
                INSERT INTO source_major_record (record_key,school_name,college_name,major_name,major_code,subject_json)
                VALUES (?, '选项测试', '测试学院', ?, ?, '{}')
                """, major[0], major[1], major[2]);
        mockMvc.perform(get("/api/universities/source-records/major-options"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()", is(6)))
                .andExpect(jsonPath("$.data[*].name", hasItems("计算机科学与技术", "大数据技术与工程", "电子信息", "人工智能", "人工智能科学与工程", "特殊交叉学科")))
                .andExpect(jsonPath("$.data[?(@.name == '计算机科学与技术')].aliases[*]", hasItems("计算机科学与技术", "081200", "计算机科学与技术02计算机视觉")))
                .andExpect(jsonPath("$.data[?(@.name == '大数据技术与工程')].aliases[*]", hasItems("大数据技术与工程（中外合作）", "085411")));
        assertEquals("计算机科学与技术02计算机视觉", jdbc.queryForObject("SELECT major_name FROM source_major_record WHERE record_key='OPTIONS-2'", String.class));
    }

    private void school(String name, boolean is985, boolean is211, boolean isFirstClass, String province, String original) {
        jdbc.update("INSERT INTO source_school_record (school_name,original_json,is_985,is_211,is_double_first_class,province) VALUES (?,?,?,?,?,?)",
                name, original, is985, is211, isFirstClass, province);
    }
}

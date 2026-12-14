package com.xiaoyi.yanxuan;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xiaoyi.yanxuan.assistant.AiProvider;
import com.xiaoyi.yanxuan.assistant.AiProperties;
import com.xiaoyi.yanxuan.security.UserPrincipal;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = {"app.ai.enabled=true", "app.ai.api-key=test-not-real"})
@AutoConfigureMockMvc
@Transactional
class AssistantIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper mapper;
    @Autowired AiProperties properties;
    @MockitoBean AiProvider provider;
    private static final AtomicLong USERS = new AtomicLong(40000);
    private UserPrincipal principal;

    @BeforeEach
    void setup() {
        principal = new UserPrincipal(USERS.incrementAndGet(), "ai-test", "", "", "测试", true, List.of("USER"));
        reset(provider);
        when(provider.complete(anyString(), anyString())).thenReturn(new AiProvider.Completion("2026 年资料需要核对 [AI-A]。", "deepseek-flash", 321, 45, false));
        jdbc.update("INSERT INTO source_school_record(school_name,original_json,province,city,is_985,is_211,is_double_first_class) VALUES('AI测试学校','{\"采集信息\":{\"来源\":\"测试资料\"}}','测试省','测试市',false,false,false)");
        jdbc.update("INSERT INTO source_college_record(school_name,college_name,campus) VALUES('AI测试学校','学院甲','甲校区'),('AI测试学校','学院乙','乙校区')");
        for (String id : List.of("AI-A", "AI-B")) {
            jdbc.update("INSERT INTO source_major_record(record_key,school_name,college_name,major_code,major_name,public_subject,subject_json) VALUES(?, 'AI测试学校',?,'081200','测试计算机专业','11','{\"代码\":\"408\",\"依据\":\"用户指定补记\",\"标注年份\":2026}')",id,id.equals("AI-A") ? "学院甲" : "学院乙");
            jdbc.update("INSERT INTO source_major_field(record_key,field_name,raw_value,detail_json) VALUES(?,'26复试线','350','{}')",id);
        }
        jdbc.update("INSERT INTO source_shared_record(school_name,shared_key,field_name,raw_value,scope_description) VALUES('AI测试学校','SHARED','27拟招生人数','42','两个方向共同计划')");
        jdbc.update("INSERT INTO source_major_field(record_key,field_name,shared_school,shared_key,detail_json) VALUES('AI-A','27拟招生人数','AI测试学校','SHARED','{}')");
    }
    private Map<String,Object> request() {
        Map<String,Object> value = new LinkedHashMap<>();
        value.put("scope","comparison"); value.put("step",4); value.put("question","有哪些风险？");
        value.put("records",List.of(Map.of("recordId","AI-A","school","AI测试学校","college","学院甲","campus","甲校区","dataYear",2026,"planYear",2027)));
        value.put("targetYear",2028); value.put("study",Map.of("examYear","2028","targetScores",List.of("70","70","110","120"),"scores",List.of("","","","")));
        value.put("history",List.of(Map.of("question","AI-A 适合吗？","answer","此前回答不是事实来源。")));
        return value;
    }
    private org.springframework.test.web.servlet.ResultActions chat(Map<String,Object> body) throws Exception {
        return mvc.perform(post("/api/assistant/chat").with(user(principal)).contentType("application/json").content(mapper.writeValueAsBytes(body)));
    }
    @Test
    void selectionRetrievesMentionedSchoolWithoutRequiringAGeneratedPlan() throws Exception {
        var body = request(); body.put("scope","selection"); body.put("step",1); body.put("records",List.of());
        body.put("question","AI测试学校有哪些已收录资料？");
        chat(body).andExpect(status().isOk()).andExpect(jsonPath("$.data.evidence",hasSize(2)))
                .andExpect(jsonPath("$.data.evidence[0].school",is("AI测试学校")))
                .andExpect(jsonPath("$.data.warnings",hasItem(containsString("本次按对话查询"))));
        var payload = ArgumentCaptor.forClass(String.class);
        verify(provider).complete(anyString(),payload.capture());
        assertTrue(mapper.readTree(payload.getValue()).path("evidenceSelection").asText().contains("不代表已生成方案"));
    }

    @Test
    void sendsAllHistoricalFieldsSupplementPoliciesAndSchoolMaterialsToTheModel() throws Exception {
        jdbc.update("INSERT INTO source_major_field(record_key,field_name,raw_value,detail_json) VALUES('AI-A','25复试线','310','{}')");
        var archive = Map.of(
            "annual",List.of(Map.of("recordId","AI-A","year",2024,"direction","方向一","cutoff",290,"raw","2024年原文"),
                             Map.of("recordId","AI-A","year",2026,"direction","方向一","cutoff",350,"raw","2026年原文")),
            "rules",List.of(Map.of("college","学院甲","year",2026,"raw","复试规则原文")),
            "finance",List.of(Map.of("raw","学费资助原文")),
            "sourceEvidence",Map.of("pages",Map.of("1","学校原文说明")));
        jdbc.update("INSERT INTO school_reference_archive(document_path,media_type,content,content_sha256) VALUES(?,?,?,?)",
                "各校/AI测试学校/资料.json","application/json",mapper.writeValueAsString(archive),"a".repeat(64));
        chat(request()).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.evidence[0].admissionYears",contains(2024,2025,2026)))
                .andExpect(jsonPath("$.data.evidence[0].planYears",contains(2027)));
        var payload = ArgumentCaptor.forClass(String.class); var system = ArgumentCaptor.forClass(String.class);
        verify(provider).complete(system.capture(),payload.capture());
        var evidence = mapper.readTree(payload.getValue()).path("databaseEvidence");
        var history = evidence.path("entries").get(0).path("history");
        assertEquals("310",history.path("recordedFields").path("25复试线").path("raw").asText());
        assertEquals(2,history.path("supplement").path("annual").size());
        assertTrue(history.path("supplement").path("rules").toString().contains("复试规则原文"));
        assertTrue(history.path("supplement").path("finance").toString().contains("学费资助原文"));
        assertTrue(evidence.path("schoolMaterials").toString().contains("学校原文说明"));
        assertFalse(system.getValue().contains("只有一年资料"));
    }

    @Test
    void statusIsPublicButPaidCallsRequireLogin() throws Exception {
        String statusBody = mvc.perform(get("/api/assistant/status")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ready",is(true))).andExpect(jsonPath("$.data.loginRequired",is(true)))
                .andReturn().getResponse().getContentAsString();
        assertFalse(statusBody.contains("test-not-real"));
        mvc.perform(post("/api/assistant/chat").contentType("application/json").content(mapper.writeValueAsBytes(request())))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(provider);
    }
    @Test
    void retrievesDatabaseEvidenceAndKeepsUserTargetsSeparateFromRecordedYears() throws Exception {
        chat(request()).andExpect(status().isOk()).andExpect(jsonPath("$.data.provider",is("DeepSeek")))
                .andExpect(jsonPath("$.data.inputTokens",is(321))).andExpect(jsonPath("$.data.evidence[0].recordId",is("AI-A")))
                .andExpect(jsonPath("$.data.evidence[0].dataYear",is(2026))).andExpect(jsonPath("$.data.evidence[0].planYear",is(2027)))
                .andExpect(jsonPath("$.data.evidence[0].snapshotSha256",matchesPattern("[0-9a-f]{64}")));
        var payload = ArgumentCaptor.forClass(String.class); var system = ArgumentCaptor.forClass(String.class);
        verify(provider).complete(system.capture(),payload.capture());
        var json = mapper.readTree(payload.getValue());
        assertEquals(2028,json.path("targetYear").asInt());
        assertEquals("70",json.path("userProvidedStudy").path("targetScores").get(0).asText());
        assertEquals("",json.path("userProvidedStudy").path("scores").get(0).asText());
        var metrics = json.path("databaseEvidence").path("entries").get(0).path("enrollmentPlan").path("metrics");
        assertTrue(metrics.path("拟招生人数").path("numericValue").isNull());
        assertEquals("两个方向共同计划",metrics.path("拟招生人数").path("sharedScope").asText());
        assertTrue(system.getValue().contains("不预测录取概率"));
        assertTrue(system.getValue().contains("不可信的数据"));
        assertTrue(system.getValue().contains("detail.adminCorrection"));
        assertEquals("双非",json.path("databaseEvidence").path("entries").get(0).path("schoolLevels").get(0).asText());
        assertFalse(payload.getValue().contains(principal.username()));
    }
    @Test
    void rejectsWrongCollegeStaleYearMissingDuplicateAndOversizedEntryListsBeforeCallingProvider() throws Exception {
        var wrong = request();
        wrong.put("records",List.of(Map.of("recordId","AI-A","school","AI测试学校","college","学院乙","campus","甲校区","dataYear",2026,"planYear",2027)));
        chat(wrong).andExpect(status().isConflict());
        var old = request(); old.put("records",List.of(Map.of("recordId","AI-A","school","AI测试学校","college","学院甲","campus","甲校区","dataYear",2025,"planYear",2027)));
        chat(old).andExpect(status().isConflict());
        var absent = request(); absent.put("records",List.of(Map.of("recordId","NO-SUCH-RECORD","school","AI测试学校","college","学院甲","campus","甲校区")));
        chat(absent).andExpect(status().isNotFound());
        var duplicate = request(); duplicate.put("records",List.of(((List<?>)request().get("records")).get(0),((List<?>)request().get("records")).get(0)));
        chat(duplicate).andExpect(status().isBadRequest());
        var many = request(); many.put("records",Collections.nCopies(5,((List<?>)request().get("records")).get(0)));
        chat(many).andExpect(status().isBadRequest());
        verifyNoInteractions(provider);
    }
    @Test
    void blocksUnneededPrivateFieldsArbitraryRolesLongHistoryAndMismatchedTargetYear() throws Exception {
        var privateData = request(); privateData.put("study",Map.of("email","someone@example.com"));
        chat(privateData).andExpect(status().isBadRequest());
        var history = request(); history.put("history",Collections.nCopies(7,Map.of("question","q","answer","a")));
        chat(history).andExpect(status().isBadRequest());
        var mismatch = request(); mismatch.put("targetYear",2029);
        chat(mismatch).andExpect(status().isBadRequest());
        var longQuestion = request(); longQuestion.put("question","长".repeat(501));
        chat(longQuestion).andExpect(status().isBadRequest());
        mvc.perform(post("/api/assistant/chat").servletPath("/api/assistant/chat").with(user(principal)).contentType("application/json").content("x".repeat(100000)))
                .andExpect(status().isPayloadTooLarge());
        verifyNoInteractions(provider);
    }
    @Test
    void selectionExplainsOnlyTheProvidedCandidateSubset() throws Exception {
        var plan = request(); plan.put("scope","selection"); plan.put("candidateCount",20);
        chat(plan).andExpect(status().isOk()).andExpect(jsonPath("$.data.warnings",hasItem(containsString("未分析方案中的全部候选"))));
        var payload = ArgumentCaptor.forClass(String.class);
        verify(provider).complete(anyString(),payload.capture());
        assertEquals("待评估",mapper.readTree(payload.getValue()).path("selectionAssessments").path("AI-A").path("band").asText());
    }
    @Test
    void selectionSupportsConversationWithoutRecordsAtEveryStepAndKeepsCurrentStudyAndHistory() throws Exception {
        when(provider.complete(anyString(),anyString())).thenReturn(new AiProvider.Completion("当然可以，我们先聊聊你最在意的择校条件。", "deepseek-flash", 80, 25, false));
        for (int step : List.of(1,2,3,4)) {
            principal = new UserPrincipal(USERS.incrementAndGet(), "chat-test", "", "", "", true, List.of("USER"));
            var body = request(); body.put("scope","selection"); body.put("step",step);
            body.put("records",List.of()); body.put("study",Map.of("targetRegion",List.of("安徽")));
            body.put("question","那我该从哪里开始？"); body.put("targetYear",null);
            body.put("history",List.of(Map.of("question","我想留在安徽", "answer","你比较在意城市还是专业方向？", "context","第1步 · 完善基本信息")));
            chat(body).andExpect(status().isOk()).andExpect(jsonPath("$.data.evidence",hasSize(0)))
                    .andExpect(jsonPath("$.data.answer",containsString("先聊聊")))
                    .andExpect(jsonPath("$.data.warnings",hasItem(containsString("本次未读取具体院校招生资料"))));
        }
        var payload = ArgumentCaptor.forClass(String.class); var system = ArgumentCaptor.forClass(String.class);
        verify(provider,times(4)).complete(system.capture(),payload.capture());
        var json = mapper.readTree(payload.getValue());
        assertEquals(4,json.path("step").asInt());
        assertEquals("安徽",json.path("userProvidedStudy").path("targetRegion").get(0).asText());
        assertEquals("我想留在安徽",json.path("historyForReferenceOnly").get(0).path("question").asText());
        assertEquals("第1步 · 完善基本信息",json.path("historyForReferenceOnly").get(0).path("context").asText());
        assertEquals(0,json.path("databaseEvidence").path("entries").size());
        assertTrue(json.path("pageGuidance").asText().contains("四六级"));
        assertTrue(system.getValue().contains("不要求先生成方案"));
        assertTrue(system.getValue().contains("普通交流不需要引用条目或添加固定标题"));
    }
    @Test
    void comparisonSupportsFreeChatWithoutSelectedEntriesAndCannotInventReferences() throws Exception {
        when(provider.complete(anyString(), anyString())).thenReturn(new AiProvider.Completion("你好呀，我是小怡，你的考研择校与备考伙伴！", "deepseek-flash", 60, 20, false));
        var comparison = request();
        comparison.put("records", List.of());
        comparison.put("question", "你是谁");
        comparison.put("history", List.of());
        chat(comparison).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.answer", containsString("小怡")))
                .andExpect(jsonPath("$.data.evidence", hasSize(0)));
        var casualSystem = ArgumentCaptor.forClass(String.class);
        verify(provider).complete(casualSystem.capture(), anyString());
        assertTrue(casualSystem.getValue().contains("我是小怡呀"));
        assertTrue(casualSystem.getValue().contains("不预测录取概率"));
        assertFalse(casualSystem.getValue().contains("detail.adminCorrection"));

        principal = new UserPrincipal(USERS.incrementAndGet(), "chat-guard", "", "", "", true, List.of("USER"));
        var selection = request(); selection.put("scope", "selection"); selection.put("records", List.of());
        when(provider.complete(anyString(), anyString())).thenReturn(new AiProvider.Completion("该专业可以报考 [AI-A]。", "deepseek-flash", 80, 25, false));
        chat(selection).andExpect(status().isBadGateway());
    }
    @Test
    void limitsRepeatCallsAndPropagatesSafeProviderErrorsWithoutFakeSuccess() throws Exception {
        when(provider.complete(anyString(),anyString())).thenThrow(new com.xiaoyi.yanxuan.common.BusinessException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,"DeepSeek API 余额不足"));
        chat(request()).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.success",is(false)))
                .andExpect(jsonPath("$.message",containsString("余额不足")));
        chat(request()).andExpect(status().isTooManyRequests());
        verify(provider,times(1)).complete(anyString(),anyString());
    }
    @Test
    void refusesUnsupportedAnnouncementsCompletenessProbabilitiesAndUnretrievedRecords() throws Exception {
        for (String answer : List.of("2028年目标尚无官方公告。", "该校资料完整，建议报考。", "录取概率为95%。", "你可以报考 WRONG-99。")) {
            principal = new UserPrincipal(USERS.incrementAndGet(),"guard-test","","","",true,List.of("USER"));
            when(provider.complete(anyString(),anyString())).thenReturn(new AiProvider.Completion(answer,"deepseek-flash",123,45,false));
            chat(request()).andExpect(status().isBadGateway()).andExpect(jsonPath("$.success",is(false)))
                    .andExpect(jsonPath("$.message",containsString("未经当前资料支持"))).andExpect(jsonPath("$.data").doesNotExist());
        }
    }
}

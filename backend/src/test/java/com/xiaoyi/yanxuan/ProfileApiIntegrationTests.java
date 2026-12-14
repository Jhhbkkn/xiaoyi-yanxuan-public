package com.xiaoyi.yanxuan;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Year;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ProfileApiIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    @Test
    void everyProfileEndpointRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/profile")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/profile/import-local").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void profileAndGoalPersistAcrossIndependentLogins() throws Exception {
        String token = register("persist");
        ObjectNode data = defaults(token);
        data.put("nickname", "  小怡同学  ").put("motto", "认真学习").put("gender", "女")
                .put("birthYear", "2004").put("avatar", "reading").put("fallbackAvatar", "book")
                .put("school", "测试大学").put("major", "计算机科学与技术").put("identity", "在校生")
                .put("degree", "本科").put("educationType", "专升本")
                .put("graduation", "2027").put("examYear", "2028").put("applyType", "专硕")
                .put("studyMode", "全日制");
        data.putArray("targetMajor").add("计算机技术").add("软件工程");
        data.putArray("targetRegion").add("上海").add("江苏");
        data.putArray("targetSchool").add("甲大学").add("乙大学").add("丙大学");
        write(token, data, false).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.saved", is(true)))
                .andExpect(jsonPath("$.data.profile.nickname", is("小怡同学")));
        // A fresh login has no shared browser storage or HTTP session.
        String secondDevice = login("persist");
        JsonNode result = read(secondDevice).path("profile");
        data.put("nickname", "小怡同学");
        assertEquals(data, result);
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM user_profile", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM user_exam_goal", Integer.class));
    }

    @Test
    void accountIdentityAlwaysComesFromToken() throws Exception {
        String first = register("first"), second = register("second");
        ObjectNode data = defaults(first).put("nickname", "甲同学").put("userId", 999999).put("roles", "ADMIN");
        write(first, data, false).andExpect(status().isOk());
        assertEquals("", read(second).path("profile").path("nickname").asText());
        mvc.perform(get("/api/profile").param("userId", "999999").header("Authorization", "Bearer " + first))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.profile.nickname", is("甲同学")));
        write(second, defaults(second).put("nickname", "乙同学"), false).andExpect(status().isOk());
        assertEquals("甲同学", read(first).path("profile").path("nickname").asText());
        assertEquals("乙同学", read(second).path("profile").path("nickname").asText());
    }

    @Test
    void legacyImportIsIdempotentAndNeverOverwritesSavedData() throws Exception {
        String token = register("import");
        ObjectNode old = defaults(token).put("nickname", "旧资料").put("examYear", "暂未确定");
        write(token, old, true).andExpect(status().isOk()).andExpect(jsonPath("$.data.imported", is(true)));
        write(token, old.deepCopy().put("nickname", "重复导入"), true).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.imported", is(false)))
                .andExpect(jsonPath("$.data.profile.nickname", is("旧资料")));
        write(token, old.deepCopy().put("nickname", "新资料"), false).andExpect(status().isOk());
        write(token, old, true).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.profile.nickname", is("新资料")));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM user_profile", Integer.class));
    }

    @Test
    void optionalFieldsCanBeClearedAndBothTablesAreUpdated() throws Exception {
        String token = register("clear");
        ObjectNode defaults = completeGoal(defaults(token));
        ObjectNode populated = defaults.deepCopy().put("nickname", "昵称").put("birthYear", "2000");
        populated.putArray("targetMajor").add("计算机");
        write(token, populated, false).andExpect(status().isOk());
        ObjectNode cleared = defaults.deepCopy();
        cleared.putNull("nickname").putNull("birthYear").putNull("targetMajor");
        write(token, cleared, false).andExpect(status().isOk());
        assertEquals(defaults, read(token).path("profile"));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM user_profile WHERE birth_year IS NULL", Integer.class));
    }

    @Test
    void invalidFieldsCannotChangeExistingProfileOrGoal() throws Exception {
        String token = register("validation");
        ObjectNode valid = completeGoal(defaults(token)).put("nickname", "原昵称");
        valid.putArray("targetMajor").add("原目标");
        write(token, valid, false).andExpect(status().isOk());
        ObjectNode[] invalid = {
                valid.deepCopy().put("nickname", "长".repeat(31)),
                valid.deepCopy().put("gender", "未知选项"),
                valid.deepCopy().put("birthYear", String.valueOf(Year.now().getValue() + 1)),
                valid.deepCopy().put("birthYear", "abc"),
                valid.deepCopy().put("graduation", "1800"),
                valid.deepCopy().put("examYear", "9999"),
                valid.deepCopy().put("avatar", "../../photo.png"),
                valid.deepCopy().put("fallbackAvatar", "cat"),
                valid.deepCopy().put("degree", "本科").put("educationType", "高职专科"),
                valid.deepCopy().put("identity", "未知身份"),
                valid.deepCopy().put("degree", "专科").put("educationType", "专升本"),
                valid.deepCopy().put("targetMajor", "长".repeat(101)),
        };
        for (ObjectNode data : invalid) write(token, data, false).andExpect(status().isBadRequest());
        assertEquals(valid, read(token).path("profile"));
        mvc.perform(put("/api/profile").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{broken"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void simultaneousImportsChooseOneCompleteProfile() throws Exception {
        String account = "concurrent-" + System.nanoTime();
        String token = register(account);
        var pool = Executors.newFixedThreadPool(2);
        try {
            ObjectNode base = defaults(token);
            CountDownLatch start = new CountDownLatch(1);
            var a = pool.submit(() -> { start.await(); return imported(token, base.deepCopy().put("nickname", "甲").put("targetMajor", "甲目标")); });
            var b = pool.submit(() -> { start.await(); return imported(token, base.deepCopy().put("nickname", "乙").put("targetMajor", "乙目标")); });
            start.countDown();
            JsonNode first = a.get(15, TimeUnit.SECONDS), second = b.get(15, TimeUnit.SECONDS);
            assertTrue(first.path("imported").asBoolean() ^ second.path("imported").asBoolean());
            JsonNode finalData = read(token).path("profile");
            assertEquals(finalData.path("nickname").asText() + "目标", finalData.path("targetMajor").get(0).asText());
            assertEquals(first.path("profile"), second.path("profile"));
        } finally {
            pool.shutdownNow();
            jdbc.update("DELETE FROM app_user WHERE email = ?", account + "@profile-test.example");
        }
    }

    @Test
    void goalRequiresThreeCoreFieldsAndFailureIsAtomic() throws Exception {
        String token = register("required");
        ObjectNode original = defaults(token).put("nickname", "原昵称");
        write(token, original, false).andExpect(status().isOk());
        ObjectNode incomplete = original.deepCopy().put("nickname", "不应保存").put("examYear", "2028");
        write(token, incomplete, false).andExpect(status().isBadRequest());
        assertEquals(original, read(token).path("profile"));
        write(token, completeGoal(incomplete), false).andExpect(status().isOk());
        write(token, completeGoal(incomplete).put("studyMode", ""), false).andExpect(status().isBadRequest());
    }

    @Test
    void existingSingleValueGoalsRemainReadableAndBecomeArrays() throws Exception {
        String token = register("old-goal");
        write(token, defaults(token), false).andExpect(status().isOk());
        jdbc.update("UPDATE user_exam_goal SET target_major=?, target_region=?, target_school=?", "计算机技术", "上海、江苏", "甲大学");
        ObjectNode data = defaults(token);
        assertEquals("甲大学", data.path("targetSchool").get(0).asText());
        assertEquals(2, data.path("targetRegion").size());
        data.putArray("targetSchool").add("甲大学").add("乙大学").add("甲大学");
        write(token, completeGoal(data), false).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.profile.targetSchool.length()", is(2)));
        assertEquals("[\"甲大学\",\"乙大学\"]", jdbc.queryForObject("SELECT target_school FROM user_exam_goal", String.class));
        assertTrue(!read(token).path("profile").has("grade"));
    }

    @Test
    void bothDegreeTypesPersistAcrossIndependentLogins() throws Exception {
        String token = register("both-types");
        ObjectNode data = completeGoal(defaults(token)).put("applyType", "学硕/专硕");
        data.putArray("targetMajor").add("大数据技术与工程").add("计算机科学与技术");
        write(token, data, false).andExpect(status().isOk());
        assertEquals(data, read(login("both-types")).path("profile"));
        write(token, data.deepCopy().put("applyType", "学硕和专硕"), false).andExpect(status().isBadRequest());
        assertEquals(data, read(token).path("profile"));
    }

    private ObjectNode completeGoal(ObjectNode data) {
        return data.put("examYear", "2028").put("applyType", "专硕").put("studyMode", "全日制");
    }

    private String register(String name) throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(java.util.Map.of("identity", name + "@profile-test.example", "password", "Study123!"))))
                .andExpect(status().isOk());
        return login(name);
    }

    private String login(String name) throws Exception {
        String response = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(java.util.Map.of("identity", name + "@profile-test.example", "password", "Study123!", "role", "USER"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(response).path("data").path("accessToken").asText();
    }

    private JsonNode read(String token) throws Exception {
        return json.readTree(mvc.perform(get("/api/profile").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
    }

    private ObjectNode defaults(String token) throws Exception { return (ObjectNode) read(token).path("profile"); }

    private ResultActions write(String token, ObjectNode data, boolean importing) throws Exception {
        var request = importing ? post("/api/profile/import-local") : put("/api/profile");
        return mvc.perform(request.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(data)));
    }

    private JsonNode imported(String token, ObjectNode data) throws Exception {
        return json.readTree(write(token, data, true).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("data");
    }
}

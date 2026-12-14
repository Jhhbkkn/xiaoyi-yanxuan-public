package com.xiaoyi.yanxuan;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.workspace.min-data-year=2026")
@AutoConfigureMockMvc
@Transactional
class WorkspaceIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;

    private static final String SCHOOL = "工作台大学";
    private static final String CAMPUS_A = "甲校区";
    private static final String CAMPUS_C = "丙校区";
    private static final String OLD = "WK-OLD";
    private static final String NO_PLAN = "WK-NOPLAN";
    private static final String BOTH = "WK-BOTH";
    private static final String GLOBAL = "WK-GLOBAL";

    @BeforeEach
    void fixtures() {
        jdbc.update("INSERT INTO source_school_record(school_name,original_json) VALUES(?,?)", SCHOOL, "{}");
        jdbc.update("INSERT INTO source_college_record(school_name,college_name,campus) VALUES(?,?,?),(?,?,?),(?,?,?)",
                SCHOOL, "甲学院", CAMPUS_A, SCHOOL, "乙学院", null, SCHOOL, "丙学院", CAMPUS_C);
        jdbc.update("""
                INSERT INTO source_major_record(record_key,school_name,college_name,major_code,major_name)
                VALUES(?,?,?,?,?),(?,?,?,?,?),(?,?,?,?,?),(?,?,?,?,?)
                """, OLD, SCHOOL, "甲学院", "081200", "旧年份专业",
                NO_PLAN, SCHOOL, "甲学院", "081200", "缺计划年份专业",
                BOTH, SCHOOL, "乙学院", "081200", "双年份专业",
                GLOBAL, SCHOOL, "丙学院", "081200", "全局年份对照专业");
        field(OLD, "25复试线", "320");
        field(NO_PLAN, "26复试线", "330");
        field(BOTH, "26复试线", "340");
        field(BOTH, "27拟招生人数", "20");
        field(GLOBAL, "26复试线", "350");
    }

    @Test
    void workspaceEndpointsRequireAuthentication() throws Exception {
        mvc.perform(get("/api/comparison/current")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/comparison/schemes")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/selection-schemes")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/browsing")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/workspace/import/precheck").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void selectionImportUsesSamePartialLimit() throws Exception {
        String token = register("selection-import-" + System.nanoTime() + "@test.example");
        List<Map<String, Object>> imports = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            imports.add(Map.of("clientKey", "sel-import-" + i, "title", "导入择校" + i,
                    "form", Map.of("targetMajor", List.of("计算机技术")), "count", 1));
        }
        JsonNode report = postData(token, "/api/workspace/import",
                importRequest("CURRENT_ONLY", null, List.of(), imports, List.of()));
        List<JsonNode> results = items(report);
        for (int i = 0; i < 8; i++) assertEquals("IMPORTED", results.get(i).path("status").asText());
        assertEquals("LIMIT", results.get(8).path("status").asText());
        assertEquals(8, getData(token, "/api/selection-schemes").size());
    }

    @Test
    void metaIsPublicAndReportsConfiguredLimits() throws Exception {
        JsonNode data = getData(null, "/api/workspace/meta");
        assertEquals(2026, data.path("minDataYear").asInt());
        assertEquals(100, data.path("browsingLimit").asInt());
        assertEquals(4, data.path("maxComparisonEntries").asInt());
        assertEquals(12, data.path("maxComparisonSchemes").asInt());
        assertEquals(8, data.path("maxSelectionSchemes").asInt());
    }

    @Test
    void yearMatrixAndCampusValidationFollowEachMajor() throws Exception {
        String token = register("years-" + System.nanoTime() + "@test.example");
        JsonNode empty = getData(token, "/api/comparison/current");
        assertEquals(0, empty.path("revision").asInt());
        assertTrue(empty.path("selected").isEmpty());

        saveCurrent(token, List.of(ref(BOTH, "乙学院", "", 2026, 2027)), 0)
                .andExpect(status().isOk());
        JsonNode first = getData(token, "/api/comparison/current");
        assertEquals(1, first.path("revision").asInt());
        assertEquals(2026, first.path("selected").get(0).path("dataYear").asInt());
        assertEquals(2027, first.path("selected").get(0).path("planYear").asInt());

        saveCurrent(token, List.of(ref(NO_PLAN, "甲学院", CAMPUS_A, 2026, null)), 1)
                .andExpect(status().isOk());
        saveCurrent(token, List.of(ref(OLD, "甲学院", CAMPUS_A, null, null)), 2)
                .andExpect(status().isOk());

        // Old-only major: canonical is null/null, so submitting 2025 is a data change.
        assertDataChange(saveCurrent(token, List.of(ref(OLD, "甲学院", CAMPUS_A, 2025, null)), 3),
                "YEAR_NOT_RECORDED", 0);
        // Source has a year but submitted null: not allowed.
        assertDataChange(saveCurrent(token, List.of(ref(BOTH, "乙学院", "", null, 2027)), 3),
                "YEAR_NULL_NOT_ALLOWED", 0);
        // Source has 2026, submitted 2025.
        assertDataChange(saveCurrent(token, List.of(ref(BOTH, "乙学院", "", 2025, 2027)), 3),
                "YEAR_MISMATCH", 0);
        // Global 2027 exists on another major; this major must stay 2026.
        assertDataChange(saveCurrent(token, List.of(ref(GLOBAL, "丙学院", CAMPUS_C, 2027, null)), 3),
                "YEAR_MISMATCH", 0);
        // Campus null and "" are equivalent; a different campus is not.
        saveCurrent(token, List.of(ref(BOTH, "乙学院", null, 2026, 2027)), 3)
                .andExpect(status().isOk());
        assertDataChange(saveCurrent(token, List.of(ref(BOTH, "乙学院", "乙校区", 2026, 2027)), 4),
                "CAMPUS_MISMATCH", 0);
        assertDataChange(saveCurrent(token, List.of(ref(OLD, "甲学院", "乙校区", null, null)), 4),
                "CAMPUS_MISMATCH", 0);

        // Identity key excludes years: same major twice is rejected even with different years.
        saveCurrent(token, List.of(ref(BOTH, "乙学院", "", 2026, 2027), ref(BOTH, "乙学院", "", 2025, 2026)), 4)
                .andExpect(status().isBadRequest());
        // More than four entries is rejected, never truncated.
        saveCurrent(token, List.of(
                ref(BOTH, "乙学院", "", 2026, 2027),
                ref(NO_PLAN, "甲学院", CAMPUS_A, 2026, null),
                ref(OLD, "甲学院", CAMPUS_A, null, null),
                ref(GLOBAL, "丙学院", CAMPUS_C, 2026, null),
                ref(OLD, "甲学院", CAMPUS_A, null, null)), 4)
                .andExpect(status().isBadRequest());

        // Stale baseRevision returns the current revision and content.
        MvcResult stale = saveCurrent(token, List.of(ref(GLOBAL, "丙学院", CAMPUS_C, 2026, null)), 3)
                .andExpect(status().isConflict()).andReturn();
        JsonNode conflict = json.readTree(stale.getResponse().getContentAsString()).path("data");
        assertEquals("REVISION_CONFLICT", conflict.path("type").asText());
        assertEquals(4, conflict.path("currentRevision").asInt());
        assertEquals(1, conflict.path("current").path("selected").size());
    }

    @Test
    void comparisonSchemesPreserveOrderRevisionAndTombstone() throws Exception {
        String token = register("schemes-" + System.nanoTime() + "@test.example");
        String key = "cmp-scheme-" + System.nanoTime();
        List<Map<String, Object>> entries = List.of(
                ref(BOTH, "乙学院", "", 2026, 2027),
                ref(NO_PLAN, "甲学院", CAMPUS_A, 2026, null),
                ref(OLD, "甲学院", CAMPUS_A, null, null));

        JsonNode created = postData(token, "/api/comparison/schemes", scheme(key, "方案A", entries));
        assertEquals(0, created.path("revision").asInt());
        String createdAt = created.path("createdAt").asText();
        assertEquals(BOTH, created.path("entries").get(0).path("majorId").asText());
        assertEquals(NO_PLAN, created.path("entries").get(1).path("majorId").asText());
        assertEquals(OLD, created.path("entries").get(2).path("majorId").asText());

        // Same client_key + same content is idempotent, including createdAt.
        JsonNode again = postData(token, "/api/comparison/schemes", scheme(key, "方案A", entries));
        assertEquals(0, again.path("revision").asInt());
        assertEquals(createdAt, again.path("createdAt").asText());

        // Same client_key + different content is a conflict, never merged.
        assertEquals(409, postStatus(token, "/api/comparison/schemes", scheme(key, "方案B", entries)));
        JsonNode list = getData(token, "/api/comparison/schemes");
        assertEquals(1, list.size());
        assertEquals("方案A", list.get(0).path("title").asText());
        assertEquals(3, list.get(0).path("entries").size());

        JsonNode updated = putData(token, "/api/comparison/schemes/" + key,
                Map.of("title", "方案A2", "entries", entries, "baseRevision", 0));
        assertEquals(1, updated.path("revision").asInt());
        assertEquals(createdAt, updated.path("createdAt").asText());
        assertNotEquals(updated.path("createdAt").asText(), updated.path("updatedAt").asText());
        assertEquals(409, putStatus(token, "/api/comparison/schemes/" + key,
                Map.of("title", "旧标题", "entries", entries, "baseRevision", 0)));

        deleteWithRevision(token, "/api/comparison/schemes/" + key, 1).andExpect(status().isOk());
        assertTrue(getData(token, "/api/comparison/schemes").isEmpty());
        // Tombstone must not be resurrected by create/update, and delete stays idempotent.
        JsonNode deleted = json.readTree(postStatusBody(token, "/api/comparison/schemes", scheme(key, "方案A", entries)))
                .path("data");
        assertEquals("DELETED", deleted.path("type").asText());
        JsonNode deletedUpdate = json.readTree(putStatusBody(token, "/api/comparison/schemes/" + key,
                Map.of("title", "复活", "entries", entries, "baseRevision", 2))).path("data");
        assertEquals("DELETED", deletedUpdate.path("type").asText());
        deleteWithRevision(token, "/api/comparison/schemes/" + key, 2).andExpect(status().isOk());
    }

    @Test
    void comparisonSchemeLimitIsRejectedWithoutTruncation() throws Exception {
        String token = register("scheme-limit-" + System.nanoTime() + "@test.example");
        List<Map<String, Object>> entries = List.of(ref(BOTH, "乙学院", "", 2026, 2027));
        for (int i = 0; i < 12; i++) {
            postData(token, "/api/comparison/schemes", scheme("limit-" + i, "方案" + i, entries));
        }
        assertEquals(12, getData(token, "/api/comparison/schemes").size());
        assertEquals(400, postStatus(token, "/api/comparison/schemes", scheme("limit-13", "方案13", entries)));
        assertEquals(12, getData(token, "/api/comparison/schemes").size());
    }

    @Test
    void selectionSchemesPreserveFormOrderAndTombstone() throws Exception {
        String token = register("selection-" + System.nanoTime() + "@test.example");
        String key = "sel-scheme-" + System.nanoTime();
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("targetMajor", List.of("计算机技术", "软件工程"));
        form.put("targetRegion", List.of("华东", "华北"));
        form.put("tiers", List.of(Map.of("level", "冲"), Map.of("level", "稳")));

        JsonNode created = postData(token, "/api/selection-schemes",
                Map.of("clientKey", key, "title", "择校A", "form", form, "count", 2));
        assertEquals(0, created.path("revision").asInt());
        assertEquals("计算机技术", created.path("form").path("targetMajor").get(0).asText());
        assertEquals("软件工程", created.path("form").path("targetMajor").get(1).asText());
        assertEquals("华东", created.path("form").path("targetRegion").get(0).asText());

        JsonNode again = postData(token, "/api/selection-schemes",
                Map.of("clientKey", key, "title", "择校A", "form", form, "count", 2));
        assertEquals(0, again.path("revision").asInt());
        assertEquals(409, postStatus(token, "/api/selection-schemes",
                Map.of("clientKey", key, "title", "择校B", "form", form, "count", 2)));

        JsonNode updated = putData(token, "/api/selection-schemes/" + key,
                Map.of("title", "择校A2", "form", form, "count", 3, "baseRevision", 0));
        assertEquals(1, updated.path("revision").asInt());
        deleteWithRevision(token, "/api/selection-schemes/" + key, 1).andExpect(status().isOk());
        assertTrue(getData(token, "/api/selection-schemes").isEmpty());
        JsonNode deleted = json.readTree(postStatusBody(token, "/api/selection-schemes",
                Map.of("clientKey", key, "title", "择校A", "form", form, "count", 2))).path("data");
        assertEquals("DELETED", deleted.path("type").asText());
    }

    @Test
    void browsingDropsLateRequestsAfterClearAndCapsHistory() throws Exception {
        String token = register("browsing-" + System.nanoTime() + "@test.example");
        long userId = userId(token);
        Instant early = Instant.parse("2026-01-01T00:00:00Z");
        Instant later = Instant.parse("2026-02-01T00:00:00Z");

        JsonNode first = putData(token, "/api/browsing",
                browse("major:WK-BOTH", "工作台大学", BOTH, "双年份专业", early.toString()));
        assertEquals(1, first.path("records").size());
        JsonNode updated = putData(token, "/api/browsing",
                browse("major:WK-BOTH", "工作台大学", BOTH, "双年份专业", later.toString()));
        assertEquals(1, updated.path("records").size());
        assertEquals(later.toString(), updated.path("records").get(0).path("viewedAt").asText());

        // Fill directly, then one normal upsert must trim to the configured cap.
        for (int i = 0; i < 105; i++) {
            jdbc.update("""
                    INSERT INTO user_browsing_history(user_id,item_key,school_name,record_key,major_name,viewed_at)
                    VALUES(?,?,?,?,?,?)
                    """, userId, "bulk-" + i, "批量大学", "", "专业" + i,
                    java.sql.Timestamp.from(later.plusSeconds(i + 1)));
        }
        JsonNode capped = putData(token, "/api/browsing",
                browse("major:WK-OLD", "工作台大学", OLD, "旧年份专业", Instant.parse("2026-03-01T00:00:00Z").toString()));
        assertEquals(100, capped.path("records").size());

        JsonNode cleared = json.readTree(deleteRaw(token, "/api/browsing").andReturn().getResponse().getContentAsString())
                .path("data");
        assertTrue(cleared.hasNonNull("clearedAt"));
        assertTrue(getData(token, "/api/browsing").path("records").isEmpty());
        // A request whose event time is before the clear watermark is dropped.
        JsonNode dropped = putData(token, "/api/browsing",
                browse("major:WK-OLD", "工作台大学", OLD, "旧年份专业", later.toString()));
        assertTrue(dropped.path("dropped").asBoolean());
        assertTrue(dropped.path("records").isEmpty());

        putData(token, "/api/browsing",
                browse("major:WK-NOPLAN", "工作台大学", NO_PLAN, "缺计划年份专业", null));
        assertEquals(1, getData(token, "/api/browsing").path("records").size());
        deletePath(token, "/api/browsing/major:WK-NOPLAN").andExpect(status().isOk());
        assertTrue(getData(token, "/api/browsing").path("records").isEmpty());
    }

    @Test
    void importPrecheckConfirmPartialSuccessAndVersionProtection() throws Exception {
        String token = register("import-" + System.nanoTime() + "@test.example");
        // Current comparison import: ready, then identical, then conflict.
        Map<String, Object> current = Map.of("selected", List.of(ref(OLD, "甲学院", CAMPUS_A, null, null)));
        JsonNode pre = postData(token, "/api/workspace/import/precheck",
                importRequest("CURRENT_ONLY", current, List.of(), List.of(), List.of()));
        assertEquals("READY", pre.path("results").get(0).path("status").asText());
        JsonNode confirmed = postData(token, "/api/workspace/import",
                importRequest("CURRENT_ONLY", current, List.of(), List.of(), List.of()));
        assertEquals("IMPORTED", confirmed.path("results").get(0).path("status").asText());
        JsonNode identical = postData(token, "/api/workspace/import",
                importRequest("CURRENT_ONLY", current, List.of(), List.of(), List.of()));
        assertEquals("IDENTICAL", identical.path("results").get(0).path("status").asText());
        JsonNode conflictCurrent = postData(token, "/api/workspace/import",
                importRequest("CURRENT_ONLY", Map.of("selected", List.of(ref(BOTH, "乙学院", "", 2026, 2027))),
                        List.of(), List.of(), List.of()));
        assertEquals("CONFLICT", conflictCurrent.path("results").get(0).path("status").asText());

        // Fill 11 schemes; import two new ones: one imported, one limited.
        List<Map<String, Object>> entries = List.of(ref(BOTH, "乙学院", "", 2026, 2027));
        for (int i = 0; i < 11; i++) {
            postData(token, "/api/comparison/schemes", scheme("existing-" + i, "已有" + i, entries));
        }
        Map<String, Object> importItem1 = importScheme("import-new-1", "导入1", entries);
        Map<String, Object> importItem2 = importScheme("import-new-2", "导入2", entries);
        JsonNode partial = postData(token, "/api/workspace/import",
                importRequest("CURRENT_ONLY", null, List.of(importItem1, importItem2), List.of(), List.of()));
        List<JsonNode> results = items(partial);
        assertEquals("IMPORTED", results.get(0).path("status").asText());
        assertEquals("LIMIT", results.get(1).path("status").asText());
        assertEquals(12, getData(token, "/api/comparison/schemes").size());

        // Same client_key with different content is a conflict, not an update.
        JsonNode conflictScheme = postData(token, "/api/workspace/import",
                importRequest("CURRENT_ONLY", null, List.of(importScheme("existing-0", "不同标题", entries)), List.of(), List.of()));
        assertEquals("CONFLICT", items(conflictScheme).get(0).path("status").asText());

        // Deleted tombstone is reported and not resurrected.
        deleteWithRevision(token, "/api/comparison/schemes/import-new-1", 0).andExpect(status().isOk());
        JsonNode deletedScheme = postData(token, "/api/workspace/import",
                importRequest("CURRENT_ONLY", null, List.of(importScheme("import-new-1", "导入1", entries)), List.of(), List.of()));
        assertEquals("DELETED", items(deletedScheme).get(0).path("status").asText());
    }

    @Test
    void importPreserveHistoryAllowsStaleYearsOnlyWhenExplicit() throws Exception {
        String token = register("preserve-" + System.nanoTime() + "@test.example");
        List<Map<String, Object>> staleEntries = List.of(ref(OLD, "甲学院", CAMPUS_A, 2025, null));

        JsonNode strict = postData(token, "/api/workspace/import/precheck",
                importRequest("CURRENT_ONLY", null,
                        List.of(importScheme("stale-1", "旧方案", staleEntries)), List.of(), List.of()));
        assertEquals("DATA_CHANGED", items(strict).get(0).path("status").asText());

        JsonNode preserve = postData(token, "/api/workspace/import",
                importRequest("PRESERVE_HISTORY", null,
                        List.of(importScheme("stale-1", "旧方案", staleEntries)), List.of(), List.of()));
        JsonNode result = items(preserve).get(0);
        assertEquals("IMPORTED", result.path("status").asText());
        assertTrue(result.path("stale").asBoolean());
        assertFalse(result.path("differences").isEmpty());
        JsonNode stored = getData(token, "/api/comparison/schemes").get(0);
        assertEquals(2025, stored.path("entries").get(0).path("dataYear").asInt());
        assertTrue(stored.path("stale").asBoolean());
        assertEquals("YEAR_NOT_RECORDED", stored.path("validation").get(0).path("differences").get(0).path("reason").asText());
    }

    @Test
    void importBrowsingBeforeClearWatermarkIsDropped() throws Exception {
        String token = register("browse-import-" + System.nanoTime() + "@test.example");
        deleteRaw(token, "/api/browsing").andExpect(status().isOk());
        Map<String, Object> old = browse("major:" + OLD, "工作台大学", OLD, "旧年份专业",
                Instant.parse("2026-01-01T00:00:00Z").toString());
        JsonNode report = postData(token, "/api/workspace/import",
                importRequest("CURRENT_ONLY", null, List.of(), List.of(), List.of(old)));
        assertEquals("CLEARED", items(report).get(0).path("status").asText());
        assertTrue(getData(token, "/api/browsing").path("records").isEmpty());
    }

    @Test
    void accountsAreIsolated() throws Exception {
        String identity = "isolation-" + System.nanoTime() + "@test.example";
        String a = register(identity);
        String b = register("other-" + identity);
        saveCurrent(a, List.of(ref(BOTH, "乙学院", "", 2026, 2027)), 0).andExpect(status().isOk());
        postData(a, "/api/comparison/schemes", scheme("shared-key", "A的方案", List.of(ref(BOTH, "乙学院", "", 2026, 2027))));
        putData(a, "/api/browsing", browse("major:" + BOTH, "工作台大学", BOTH, "双年份专业", null));

        assertTrue(getData(b, "/api/comparison/current").path("selected").isEmpty());
        assertTrue(getData(b, "/api/comparison/schemes").isEmpty());
        assertTrue(getData(b, "/api/browsing").path("records").isEmpty());
        // Same client_key can exist independently in another account.
        postData(b, "/api/comparison/schemes", scheme("shared-key", "B的方案", List.of(ref(BOTH, "乙学院", "", 2026, 2027))));
        assertEquals("B的方案", getData(b, "/api/comparison/schemes").get(0).path("title").asText());
        assertEquals("A的方案", getData(a, "/api/comparison/schemes").get(0).path("title").asText());
    }

    @Test
    void workspaceJsonSizeLimitsAreEnforced() throws Exception {
        String token = register("size-limit-" + System.nanoTime() + "@test.example");
        String oversized = "x".repeat(40 * 1024);

        // Selection form is capped at 32 KB serialized.
        assertEquals(400, postStatus(token, "/api/selection-schemes",
                Map.of("clientKey", "oversized-form", "title", "超长方案",
                        "form", Map.of("blob", oversized), "count", 1)));
        assertTrue(getData(token, "/api/selection-schemes").isEmpty());

        // The same limit applies to imports: the item is reported invalid instead of stored.
        Map<String, Object> imported = new LinkedHashMap<>();
        imported.put("clientKey", "oversized-import");
        imported.put("title", "超长导入");
        imported.put("form", Map.of("blob", oversized));
        imported.put("count", 1);
        JsonNode report = postData(token, "/api/workspace/import",
                importRequest("CURRENT_ONLY", null, List.of(), List.of(imported), List.of()));
        assertEquals("INVALID", items(report).get(0).path("status").asText());
        assertTrue(getData(token, "/api/selection-schemes").isEmpty());

        // Comparison references are bounded per field before serialization.
        Map<String, Object> longSchool = ref(BOTH, "乙学院", "", 2026, 2027);
        longSchool.put("school", "长".repeat(301));
        saveCurrent(token, List.of(longSchool), 0).andExpect(status().isBadRequest());
        assertEquals(400, postStatus(token, "/api/comparison/schemes",
                scheme("oversized-ref", "超长引用", List.of(longSchool))));
    }

    @Test
    void deletingAccountCascadesWorkspaceRows() throws Exception {
        String token = register("cascade-" + System.nanoTime() + "@test.example");
        long userId = userId(token);
        saveCurrent(token, List.of(ref(BOTH, "乙学院", "", 2026, 2027)), 0).andExpect(status().isOk());
        postData(token, "/api/comparison/schemes",
                scheme("cascade-comparison", "级联方案", List.of(ref(BOTH, "乙学院", "", 2026, 2027))));
        postData(token, "/api/selection-schemes",
                Map.of("clientKey", "cascade-selection", "title", "级联择校", "form", Map.of("targetMajor", List.of("计算机技术")), "count", 1));
        putData(token, "/api/browsing", browse("major:" + BOTH, SCHOOL, BOTH, "双年份专业", null));

        assertEquals(1, countRows("user_workspace_state", userId));
        assertEquals(1, countRows("user_comparison_scheme", userId));
        assertEquals(1, countRows("user_selection_scheme", userId));
        assertEquals(1, countRows("user_browsing_history", userId));

        jdbc.update("DELETE FROM app_user WHERE id=?", userId);

        assertEquals(0, countRows("user_workspace_state", userId));
        assertEquals(0, countRows("user_comparison_scheme", userId));
        assertEquals(0, countRows("user_selection_scheme", userId));
        assertEquals(0, countRows("user_browsing_history", userId));
    }

    @Test
    void freshAccountFirstAccessHandlesMissingStateRowAndEmptyJson() throws Exception {
        String token = register("fresh-state-" + System.nanoTime() + "@test.example");

        // 新账号第一次访问：没有 user_workspace_state 行，读取返回空状态而不是 500。
        JsonNode empty = getData(token, "/api/comparison/current");
        assertTrue(empty.path("selected").isEmpty());
        assertEquals(0, empty.path("revision").asInt());
        assertTrue(empty.path("updatedAt").isNull());
        assertTrue(getData(token, "/api/comparison/schemes").isEmpty());

        // 首次写入创建状态行并返回 revision 1。
        saveCurrent(token, List.of(ref(BOTH, "乙学院", "", 2026, 2027)), 0).andExpect(status().isOk());
        long userId = userId(token);
        assertEquals(1, countRows("user_workspace_state", userId));
        assertEquals(1, getData(token, "/api/comparison/current").path("revision").asInt());

        // 历史数据里可能出现空 JSON 字符串，读取应按空列表处理。
        jdbc.update("UPDATE user_workspace_state SET comparison_current_json='' WHERE user_id=?", userId);
        JsonNode blank = getData(token, "/api/comparison/current");
        assertTrue(blank.path("selected").isEmpty());
        assertEquals(1, blank.path("revision").asInt());
        assertTrue(blank.path("validation").isEmpty());

        // 空内容与原状态一致时幂等返回，不额外递增版本。
        saveCurrent(token, List.of(), 1).andExpect(status().isOk());
        assertEquals(1, getData(token, "/api/comparison/current").path("revision").asInt());
    }

    @Test @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentCurrentComparisonWritesOneWinner() throws Exception {
        String identity = "concurrent-workspace-" + System.nanoTime() + "@test.example";
        String token = register(identity);
        var pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch start = new CountDownLatch(1);
            var a = pool.submit(() -> {
                start.await();
                return saveCurrent(token, List.of(ref(BOTH, "乙学院", "", 2026, 2027)), 0)
                        .andReturn().getResponse().getStatus();
            });
            var b = pool.submit(() -> {
                start.await();
                return saveCurrent(token, List.of(ref(NO_PLAN, "甲学院", CAMPUS_A, 2026, null)), 0)
                        .andReturn().getResponse().getStatus();
            });
            start.countDown();
            List<Integer> statuses = new ArrayList<>(List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS)));
            statuses.sort(Integer::compareTo);
            assertEquals(List.of(200, 409), statuses);
            JsonNode current = getData(token, "/api/comparison/current");
            assertEquals(1, current.path("revision").asInt());
            assertEquals(1, current.path("selected").size());
        } finally {
            pool.shutdownNow();
            jdbc.update("DELETE FROM user_browsing_history WHERE user_id IN (SELECT id FROM app_user WHERE email=?)", identity);
            jdbc.update("DELETE FROM user_comparison_scheme WHERE user_id IN (SELECT id FROM app_user WHERE email=?)", identity);
            jdbc.update("DELETE FROM user_selection_scheme WHERE user_id IN (SELECT id FROM app_user WHERE email=?)", identity);
            jdbc.update("DELETE FROM user_workspace_state WHERE user_id IN (SELECT id FROM app_user WHERE email=?)", identity);
            jdbc.update("DELETE FROM app_user WHERE email=?", identity);
            jdbc.update("DELETE FROM source_major_field WHERE record_key IN (?,?,?,?)", OLD, NO_PLAN, BOTH, GLOBAL);
            jdbc.update("DELETE FROM source_major_record WHERE school_name=?", SCHOOL);
            jdbc.update("DELETE FROM source_college_record WHERE school_name=?", SCHOOL);
            jdbc.update("DELETE FROM source_school_record WHERE school_name=?", SCHOOL);
        }
    }

    private void field(String recordKey, String name, String raw) {
        jdbc.update("INSERT INTO source_major_field(record_key,field_name,raw_value,detail_json) VALUES(?,?,?,'{}')",
                recordKey, name, raw);
    }

    private Map<String, Object> ref(String majorId, String college, String campus, Integer dataYear, Integer planYear) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("school", SCHOOL);
        value.put("college", college);
        value.put("campus", campus);
        value.put("majorId", majorId);
        value.put("dataYear", dataYear);
        value.put("planYear", planYear);
        return value;
    }

    private Map<String, Object> scheme(String key, String title, List<Map<String, Object>> entries) {
        return Map.of("clientKey", key, "title", title, "entries", entries);
    }

    private Map<String, Object> importScheme(String key, String title, List<Map<String, Object>> entries) {
        return Map.of("clientKey", key, "title", title, "entries", entries);
    }

    private Map<String, Object> browse(String itemKey, String school, String majorId, String major, String viewedAt) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("itemKey", itemKey);
        value.put("school", school);
        value.put("majorId", majorId);
        value.put("major", major);
        value.put("viewedAt", viewedAt);
        return value;
    }

    private Map<String, Object> importRequest(String mode, Object current, List<Map<String, Object>> comparisonSchemes,
                                              List<Map<String, Object>> selectionSchemes, List<Map<String, Object>> browsing) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("mode", mode);
        request.put("comparisonCurrent", current);
        request.put("comparisonSchemes", comparisonSchemes);
        request.put("selectionSchemes", selectionSchemes);
        request.put("browsing", browsing);
        return request;
    }

    private List<JsonNode> items(JsonNode report) {
        List<JsonNode> values = new ArrayList<>();
        report.path("results").forEach(values::add);
        return values;
    }

    private void assertDataChange(org.springframework.test.web.servlet.ResultActions actions,
                                  String reason, int ignoredDifferenceIndex) throws Exception {
        MvcResult result = actions.andExpect(status().isConflict()).andReturn();
        JsonNode data = json.readTree(result.getResponse().getContentAsString()).path("data");
        assertEquals("DATA_CHANGED", data.path("type").asText());
        boolean found = false;
        for (JsonNode validation : data.path("differences")) {
            for (JsonNode difference : validation.path("differences")) {
                if (reason.equals(difference.path("reason").asText())) found = true;
            }
        }
        assertTrue(found, "expected reason " + reason + " in " + data);
    }

    @Test
    void deletingBrowsingCannotBeUndoneByADelayedRequestEvenWithAFutureClientClock() throws Exception {
        String token=register("history-race-"+System.nanoTime()+"@test.example");
        JsonNode first=putData(token,"/api/browsing",browse("major:"+BOTH,SCHOOL,BOTH,"专业",null));
        int stale=first.path("revision").asInt();
        deletePath(token,"/api/browsing/major:"+BOTH).andExpect(status().isOk());
        Map<String,Object> delayed=browse("major:"+BOTH,SCHOOL,BOTH,"专业",Instant.now().plusSeconds(60).toString());delayed.put("baseRevision",stale);
        putRaw(token,"/api/browsing",delayed).andExpect(status().isConflict());
        assertTrue(getData(token,"/api/browsing").path("records").isEmpty());
        putData(token,"/api/browsing",browse("major:"+BOTH,SCHOOL,BOTH,"专业",null));
        assertEquals(1,getData(token,"/api/browsing").path("records").size());
    }

    private org.springframework.test.web.servlet.ResultActions saveCurrent(String token, List<Map<String, Object>> selected,
                                                                           int baseRevision) throws Exception {
        return putRaw(token, "/api/comparison/current", Map.of("selected", selected, "baseRevision", baseRevision));
    }

    private org.springframework.test.web.servlet.ResultActions putRaw(String token, String path, Object body) throws Exception {
        if(path.equals("/api/browsing") && body instanceof Map<?,?> map && !map.containsKey("baseRevision")){
            Map<String,Object> copy=new LinkedHashMap<>();map.forEach((k,v)->copy.put(k.toString(),v));copy.put("baseRevision",getData(token,"/api/browsing").path("revision").asInt());body=copy;
        }
        return mvc.perform(put(path).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private JsonNode postData(String token, String path, Object body) throws Exception {
        MvcResult result = postRaw(token, path, body).andExpect(status().isOk()).andReturn();
        return json.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private JsonNode putData(String token, String path, Object body) throws Exception {
        MvcResult result = putRaw(token, path, body).andExpect(status().isOk()).andReturn();
        return json.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private int postStatus(String token, String path, Object body) throws Exception {
        return postRaw(token, path, body).andReturn().getResponse().getStatus();
    }

    private int putStatus(String token, String path, Object body) throws Exception {
        return putRaw(token, path, body).andReturn().getResponse().getStatus();
    }

    private String postStatusBody(String token, String path, Object body) throws Exception {
        return postRaw(token, path, body).andReturn().getResponse().getContentAsString();
    }

    private String putStatusBody(String token, String path, Object body) throws Exception {
        return putRaw(token, path, body).andReturn().getResponse().getContentAsString();
    }

    private org.springframework.test.web.servlet.ResultActions postRaw(String token, String path, Object body) throws Exception {
        if(path.startsWith("/api/workspace/import") && body instanceof Map<?,?> map && map.get("browsing") instanceof List<?> items && !items.isEmpty() && !map.containsKey("historyBaseRevision")){
            Map<String,Object> copy=new LinkedHashMap<>();map.forEach((k,v)->copy.put(k.toString(),v));copy.put("historyBaseRevision",getData(token,"/api/browsing").path("revision").asInt());body=copy;
        }
        return mvc.perform(post(path).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private org.springframework.test.web.servlet.ResultActions deleteWithRevision(String token, String path, int baseRevision) throws Exception {
        return mvc.perform(delete(path).param("baseRevision", String.valueOf(baseRevision))
                .header("Authorization", "Bearer " + token));
    }

    private org.springframework.test.web.servlet.ResultActions deleteRaw(String token, String path) throws Exception {
        return mvc.perform(delete(path).param("baseRevision",String.valueOf(path.startsWith("/api/browsing")?getData(token,"/api/browsing").path("revision").asInt():0)).header("Authorization", "Bearer " + token));
    }

    private org.springframework.test.web.servlet.ResultActions deletePath(String token, String path) throws Exception {
        return mvc.perform(delete(path).param("baseRevision",String.valueOf(path.startsWith("/api/browsing")?getData(token,"/api/browsing").path("revision").asInt():0)).header("Authorization", "Bearer " + token));
    }

    private JsonNode getData(String token, String path) throws Exception {
        MockHttpServletRequestBuilder builder = get(path);
        if (token != null) builder.header("Authorization", "Bearer " + token);
        MvcResult result = mvc.perform(builder).andExpect(status().isOk()).andReturn();
        return json.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private long userId(String token) throws Exception {
        return json.readTree(mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private int countRows(String table, long userId) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE user_id=?", Integer.class, userId);
        return value == null ? 0 : value;
    }

    private String register(String identity) throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("identity", identity, "password", "Study123!"))))
                .andExpect(status().isOk());
        return login(identity);
    }

    private String login(String identity) throws Exception {
        return json.readTree(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("identity", identity, "password", "Study123!", "role", "USER"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("data").path("accessToken").asText();
    }
}

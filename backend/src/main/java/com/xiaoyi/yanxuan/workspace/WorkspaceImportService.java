package com.xiaoyi.yanxuan.workspace;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.xiaoyi.yanxuan.common.BusinessException;
import com.xiaoyi.yanxuan.workspace.ComparisonRefResolver.Validation;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Explicit historical import. Precheck never writes; confirm re-validates under the account lock
 * and imports only the items that are still eligible. Expected per-item failures are returned in
 * the report instead of aborting the whole import.
 */
@Service
public class WorkspaceImportService {
    public static final String CURRENT_ONLY = "CURRENT_ONLY";
    public static final String PRESERVE_HISTORY = "PRESERVE_HISTORY";
    public static final int MAX_IMPORT_CURRENT_SELECTED = 20;
    public static final int MAX_IMPORT_COMPARISON_SCHEMES = 50;
    public static final int MAX_IMPORT_SELECTION_SCHEMES = 50;
    public static final int MAX_IMPORT_BROWSING_ITEMS = 500;
    private static final Set<String> MODES = Set.of(CURRENT_ONLY, PRESERVE_HISTORY);

    private final JdbcTemplate jdbc;
    private final WorkspaceSupport support;
    private final ComparisonRefResolver resolver;
    private final BrowsingService browsingService;

    public WorkspaceImportService(JdbcTemplate jdbc, WorkspaceSupport support, ComparisonRefResolver resolver, BrowsingService browsingService) {
        this.jdbc = jdbc;
        this.support = support;
        this.resolver = resolver; this.browsingService=browsingService;
    }

    public record Request(String mode, ComparisonImport comparisonCurrent,
                          List<ComparisonImportItem> comparisonSchemes,
                          List<SelectionImportItem> selectionSchemes,
                          List<BrowsingImportItem> browsing, Integer historyBaseRevision) {}

    public record ComparisonImport(List<ComparisonRef> selected) {}

    public record ComparisonImportItem(String clientKey, String title, List<ComparisonRef> entries, Instant createdAt) {}

    public record SelectionImportItem(String clientKey, String title, JsonNode form, Integer count, Instant createdAt) {}

    public record BrowsingImportItem(String itemKey, String school, String majorId, String major, Instant viewedAt) {}

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record ItemResult(String category, String clientKey, String status, boolean imported,
                             Integer revision, boolean stale, String message,
                             List<Validation> differences, Object current) {}

    public record Summary(int ready, int imported, int identical, int conflict, int dataChanged,
                          int limit, int invalid, int deleted, int cleared) {}

    public record Report(List<ItemResult> results, Summary summary) {}

    private record StateRow(List<ComparisonRef> selected, int revision, Instant updatedAt) {}

    private record ComparisonSchemeRow(String clientKey, String title, List<ComparisonRef> entries,
                                       int revision, Instant createdAt, Instant updatedAt, Instant deletedAt) {}

    private record SelectionSchemeRow(String clientKey, String title, JsonNode form, int count,
                                      int revision, Instant createdAt, Instant updatedAt, Instant deletedAt) {}

    private record BrowsingRow(String itemKey, String school, String majorId, String major, Instant viewedAt) {}

    private record BrowsingOutcome(ItemResult result, boolean newItem) {}

    @Transactional(readOnly = true)
    public Report precheck(long userId, Request request) {
        return process(userId, request, false);
    }

    @Transactional
    public Report confirm(long userId, Request request) {
        support.lock(userId);
        return process(userId, request, true);
    }

    private Report process(long userId, Request request, boolean write) {
        if (request == null) throw new BusinessException(HttpStatus.BAD_REQUEST, "缺少导入内容。");
        enforceBatchBounds(request);
        String mode = mode(request.mode());
        List<ItemResult> results = new ArrayList<>();

        if (request.comparisonCurrent() != null && request.comparisonCurrent().selected() != null
                && !request.comparisonCurrent().selected().isEmpty()) {
            results.add(currentResult(userId, request.comparisonCurrent().selected(), mode, write));
        }

        int comparisonCount = count("SELECT COUNT(*) FROM user_comparison_scheme WHERE user_id=? AND deleted_at IS NULL", userId);
        int comparisonProjected = comparisonCount;
        if (request.comparisonSchemes() != null) {
            for (ComparisonImportItem item : request.comparisonSchemes()) {
                if (item == null) {
                    results.add(result("COMPARISON_SCHEME", null, "INVALID", false, null, false,
                            "方案内容为空", List.of(), null));
                    continue;
                }
                ItemResult outcome = comparisonSchemeResult(userId, item, mode, write, comparisonProjected);
                results.add(outcome);
                if ("READY".equals(outcome.status()) || "IMPORTED".equals(outcome.status())) comparisonProjected++;
            }
        }

        int selectionCount = count("SELECT COUNT(*) FROM user_selection_scheme WHERE user_id=? AND deleted_at IS NULL", userId);
        int selectionProjected = selectionCount;
        if (request.selectionSchemes() != null) {
            for (SelectionImportItem item : request.selectionSchemes()) {
                if (item == null) {
                    results.add(result("SELECTION_SCHEME", null, "INVALID", false, null, false,
                            "择校方案内容为空", List.of(), null));
                    continue;
                }
                ItemResult outcome = selectionSchemeResult(userId, item, write, selectionProjected);
                results.add(outcome);
                if ("READY".equals(outcome.status()) || "IMPORTED".equals(outcome.status())) selectionProjected++;
            }
        }

        if (request.browsing() != null && !request.browsing().isEmpty()) {
            browsingService.checkRevision(userId,request.historyBaseRevision());
            Instant clearedAt = clearedAt(userId);
            int browsingCount = count("SELECT COUNT(*) FROM user_browsing_history WHERE user_id=?", userId);
            int browsingProjected = browsingCount;
            for (BrowsingImportItem item : request.browsing()) {
                if (item == null) {
                    results.add(result("BROWSING", null, "INVALID", false, null, false,
                            "浏览记录内容为空", List.of(), null));
                    continue;
                }
                BrowsingOutcome outcome = browsingResult(userId, item, write, browsingProjected, clearedAt);
                results.add(outcome.result());
                if (outcome.newItem() && ("READY".equals(outcome.result().status()) || "IMPORTED".equals(outcome.result().status())))
                    browsingProjected++;
            }
        }

        if(write && results.stream().anyMatch(r->"BROWSING".equals(r.category()) && r.imported())) browsingService.bump(userId);
        return new Report(results, summary(results));
    }

    private void enforceBatchBounds(Request request) {
        if (request.comparisonCurrent() != null && request.comparisonCurrent().selected() != null
                && request.comparisonCurrent().selected().size() > MAX_IMPORT_CURRENT_SELECTED) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "当前对比导入条目数量超出上限。");
        }
        if (request.comparisonSchemes() != null && request.comparisonSchemes().size() > MAX_IMPORT_COMPARISON_SCHEMES) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "单次最多导入 " + MAX_IMPORT_COMPARISON_SCHEMES + " 个对比方案，请分批导入。");
        }
        if (request.selectionSchemes() != null && request.selectionSchemes().size() > MAX_IMPORT_SELECTION_SCHEMES) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "单次最多导入 " + MAX_IMPORT_SELECTION_SCHEMES + " 个择校方案，请分批导入。");
        }
        if (request.browsing() != null && request.browsing().size() > MAX_IMPORT_BROWSING_ITEMS) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "单次最多导入 " + MAX_IMPORT_BROWSING_ITEMS + " 条浏览记录，请分批导入。");
        }
    }

    private ItemResult currentResult(long userId, List<ComparisonRef> selected, String mode, boolean write) {
        try {
            support.requireRefs(selected);
        } catch (BusinessException error) {
            return result("COMPARISON_CURRENT", null, "INVALID", false, null, false, error.getMessage(), List.of(), null);
        }
        List<Validation> validations = resolver.validate(selected);
        boolean stale = ComparisonRefResolver.hasDifferences(validations);
        StateRow current = state(userId, write);
        if (current != null && !current.selected().isEmpty()) {
            if (current.selected().equals(selected)) {
                return result("COMPARISON_CURRENT", null, "IDENTICAL", false, current.revision(), stale,
                        "账号中已有相同对比", List.of(), stateView(current));
            }
            return result("COMPARISON_CURRENT", null, "CONFLICT", false, current.revision(), stale,
                    "账号已有不同的当前对比，未覆盖", List.of(), stateView(current));
        }
        if (CURRENT_ONLY.equals(mode) && stale) {
            return result("COMPARISON_CURRENT", null, "DATA_CHANGED", false,
                    current == null ? null : current.revision(), true,
                    "当前对比条目资料已变化，未导入", ComparisonRefResolver.differences(validations), null);
        }
        if (current == null) {
            if (!write) {
                return result("COMPARISON_CURRENT", null, "READY", false, null, stale,
                        "可导入", ComparisonRefResolver.differences(validations), null);
            }
            Instant now = support.now();
            try {
                jdbc.update("""
                        INSERT INTO user_workspace_state(user_id,comparison_current_json,comparison_revision,updated_at)
                        VALUES(?,?,?,?)
                        """, userId, support.refsJson(selected), 1, support.timestamp(now));
                return result("COMPARISON_CURRENT", null, "IMPORTED", true, 1, stale,
                        "已导入", ComparisonRefResolver.differences(validations), null);
            } catch (DuplicateKeyException race) {
                return currentResult(userId, selected, mode, write);
            }
        }
        if (!write) {
            return result("COMPARISON_CURRENT", null, "READY", false, current.revision(), stale,
                    "可导入", ComparisonRefResolver.differences(validations), null);
        }
        Instant now = support.now();
        int updated = jdbc.update("""
                UPDATE user_workspace_state
                   SET comparison_current_json=?, comparison_revision=comparison_revision+1, updated_at=?
                 WHERE user_id=? AND comparison_revision=?
                """, support.refsJson(selected), support.timestamp(now), userId, current.revision());
        if (updated == 0) {
            return currentResult(userId, selected, mode, write);
        }
        return result("COMPARISON_CURRENT", null, "IMPORTED", true, current.revision() + 1, stale,
                "已导入", ComparisonRefResolver.differences(validations), null);
    }

    private ItemResult comparisonSchemeResult(long userId, ComparisonImportItem item, String mode,
                                              boolean write, int projectedCount) {
        String clientKey;
        String title;
        List<ComparisonRef> entries;
        Instant createdAt;
        try {
            clientKey = support.clientKey(item.clientKey());
            title = support.title(item.title());
            entries = item.entries();
            support.requireSchemeEntries(entries);
            createdAt = support.createdAt(item.createdAt());
        } catch (BusinessException error) {
            return result("COMPARISON_SCHEME", item.clientKey(), "INVALID", false, null, false,
                    error.getMessage(), List.of(), null);
        }
        List<Validation> validations = resolver.validate(entries);
        boolean stale = ComparisonRefResolver.hasDifferences(validations);
        ComparisonSchemeRow existing = comparisonScheme(userId, clientKey, write);
        if (existing != null) {
            if (existing.deletedAt() != null) {
                return result("COMPARISON_SCHEME", clientKey, "DELETED", false, existing.revision(), stale,
                        "账号中已删除，未复活", List.of(), null);
            }
            if (sameComparison(existing, title, entries)) {
                return result("COMPARISON_SCHEME", clientKey, "IDENTICAL", false, existing.revision(), stale,
                        "账号中已有相同方案", List.of(), comparisonView(existing));
            }
            return result("COMPARISON_SCHEME", clientKey, "CONFLICT", false, existing.revision(), stale,
                    "账号中已有不同内容，未覆盖", List.of(), comparisonView(existing));
        }
        if (projectedCount >= support.properties().maxComparisonSchemes()) {
            return result("COMPARISON_SCHEME", clientKey, "LIMIT", false, null, stale,
                    "未导入·已达上限", ComparisonRefResolver.differences(validations), null);
        }
        if (CURRENT_ONLY.equals(mode) && stale) {
            return result("COMPARISON_SCHEME", clientKey, "DATA_CHANGED", false, null, true,
                    "方案条目资料已变化，未导入", ComparisonRefResolver.differences(validations), null);
        }
        if (!write) {
            return result("COMPARISON_SCHEME", clientKey, "READY", false, null, stale,
                    "可导入", ComparisonRefResolver.differences(validations), null);
        }
        Instant now = support.now();
        try {
            jdbc.update("""
                    INSERT INTO user_comparison_scheme(user_id,client_key,title,entries_json,revision,created_at,updated_at)
                    VALUES(?,?,?,?,?,?,?)
                    """, userId, clientKey, title, support.refsJson(entries), 0,
                    support.timestamp(createdAt), support.timestamp(now));
            return result("COMPARISON_SCHEME", clientKey, "IMPORTED", true, 0, stale,
                    "已导入", ComparisonRefResolver.differences(validations), null);
        } catch (DuplicateKeyException race) {
            return comparisonSchemeResult(userId, item, mode, write, projectedCount);
        }
    }

    private ItemResult selectionSchemeResult(long userId, SelectionImportItem item, boolean write, int projectedCount) {
        String clientKey;
        String title;
        String formJson;
        JsonNode form;
        int count;
        Instant createdAt;
        try {
            clientKey = support.clientKey(item.clientKey());
            title = support.title(item.title());
            form = item.form();
            formJson = support.formJson(form);
            count = selectionCount(item.count());
            createdAt = support.createdAt(item.createdAt());
        } catch (BusinessException error) {
            return result("SELECTION_SCHEME", item.clientKey(), "INVALID", false, null, false,
                    error.getMessage(), List.of(), null);
        }
        SelectionSchemeRow existing = selectionScheme(userId, clientKey, write);
        if (existing != null) {
            if (existing.deletedAt() != null) {
                return result("SELECTION_SCHEME", clientKey, "DELETED", false, existing.revision(), false,
                        "账号中已删除，未复活", List.of(), null);
            }
            if (Objects.equals(existing.title(), title) && Objects.equals(existing.form(), form) && existing.count() == count) {
                return result("SELECTION_SCHEME", clientKey, "IDENTICAL", false, existing.revision(), false,
                        "账号中已有相同方案", List.of(), selectionView(existing));
            }
            return result("SELECTION_SCHEME", clientKey, "CONFLICT", false, existing.revision(), false,
                    "账号中已有不同内容，未覆盖", List.of(), selectionView(existing));
        }
        if (projectedCount >= support.properties().maxSelectionSchemes()) {
            return result("SELECTION_SCHEME", clientKey, "LIMIT", false, null, false,
                    "未导入·已达上限", List.of(), null);
        }
        if (!write) {
            return result("SELECTION_SCHEME", clientKey, "READY", false, null, false,
                    "可导入", List.of(), null);
        }
        Instant now = support.now();
        try {
            jdbc.update("""
                    INSERT INTO user_selection_scheme(user_id,client_key,title,form_json,candidate_count,revision,created_at,updated_at)
                    VALUES(?,?,?,?,?,?,?,?)
                    """, userId, clientKey, title, formJson, count, 0,
                    support.timestamp(createdAt), support.timestamp(now));
            return result("SELECTION_SCHEME", clientKey, "IMPORTED", true, 0, false,
                    "已导入", List.of(), null);
        } catch (DuplicateKeyException race) {
            return selectionSchemeResult(userId, item, write, projectedCount);
        }
    }

    private BrowsingOutcome browsingResult(long userId, BrowsingImportItem item, boolean write,
                                           int projectedCount, Instant clearedAt) {
        String itemKey;
        String school;
        String majorId;
        String major;
        Instant eventAt;
        try {
            school = item.school();
            support.requireText(school, 100, "院校名称");
            majorId = item.majorId();
            if (majorId != null && majorId.length() > 64) throw new BusinessException(HttpStatus.BAD_REQUEST, "专业记录 ID 过长。");
            major = item.major();
            if (major != null && major.length() > 300) throw new BusinessException(HttpStatus.BAD_REQUEST, "专业名称过长。");
            itemKey = support.itemKey(item.itemKey(), school, majorId);
            eventAt = support.viewedAt(item.viewedAt());
        } catch (BusinessException error) {
            return new BrowsingOutcome(result("BROWSING", item.itemKey(), "INVALID", false, null, false,
                    error.getMessage(), List.of(), null), false);
        }
        if (clearedAt != null && eventAt.isBefore(clearedAt)) {
            return new BrowsingOutcome(result("BROWSING", itemKey, "CLEARED", false, null, false,
                    "早于清除水位，已丢弃", List.of(), null), false);
        }
        BrowsingRow existing = browsingRow(userId, itemKey, write);
        if (existing != null) {
            if (!eventAt.isAfter(existing.viewedAt())) {
                return new BrowsingOutcome(result("BROWSING", itemKey, "IDENTICAL", false, null, false,
                        "已有相同或更新的浏览记录", List.of(), null), false);
            }
            if (!write) {
                return new BrowsingOutcome(result("BROWSING", itemKey, "READY", false, null, false,
                        "可导入", List.of(), null), false);
            }
            jdbc.update("""
                    UPDATE user_browsing_history SET school_name=?, record_key=?, major_name=?, viewed_at=?
                     WHERE user_id=? AND item_key=?
                    """, school, majorId == null ? "" : majorId, major, support.timestamp(eventAt), userId, itemKey);
            return new BrowsingOutcome(result("BROWSING", itemKey, "IMPORTED", true, null, false,
                    "已导入", List.of(), null), false);
        }
        if (projectedCount >= support.properties().browsingLimit()) {
            return new BrowsingOutcome(result("BROWSING", itemKey, "LIMIT", false, null, false,
                    "未导入·已达上限", List.of(), null), false);
        }
        if (!write) {
            return new BrowsingOutcome(result("BROWSING", itemKey, "READY", false, null, false,
                    "可导入", List.of(), null), true);
        }
        jdbc.update("""
                INSERT INTO user_browsing_history(user_id,item_key,school_name,record_key,major_name,viewed_at)
                VALUES(?,?,?,?,?,?)
                """, userId, itemKey, school, majorId == null ? "" : majorId, major, support.timestamp(eventAt));
        return new BrowsingOutcome(result("BROWSING", itemKey, "IMPORTED", true, null, false,
                "已导入", List.of(), null), true);
    }

    private StateRow state(long userId, boolean forUpdate) {
        List<StateRow> rows = jdbc.query("""
                SELECT comparison_current_json,comparison_revision,updated_at
                  FROM user_workspace_state WHERE user_id=? """ + (forUpdate ? " FOR UPDATE" : ""),
                (rs, index) -> new StateRow(support.refs(rs.getString(1)), rs.getInt(2), support.instant(rs, 3)),
                userId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private ComparisonSchemeRow comparisonScheme(long userId, String clientKey, boolean forUpdate) {
        List<ComparisonSchemeRow> rows = jdbc.query("""
                SELECT client_key,title,entries_json,revision,created_at,updated_at,deleted_at
                  FROM user_comparison_scheme WHERE user_id=? AND client_key=? """ + (forUpdate ? " FOR UPDATE" : ""),
                (rs, index) -> new ComparisonSchemeRow(rs.getString(1), rs.getString(2),
                        support.refs(rs.getString(3)), rs.getInt(4), support.instant(rs, 5),
                        support.instant(rs, 6), support.instant(rs, 7)), userId, clientKey);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private SelectionSchemeRow selectionScheme(long userId, String clientKey, boolean forUpdate) {
        List<SelectionSchemeRow> rows = jdbc.query("""
                SELECT client_key,title,form_json,candidate_count,revision,created_at,updated_at,deleted_at
                  FROM user_selection_scheme WHERE user_id=? AND client_key=? """ + (forUpdate ? " FOR UPDATE" : ""),
                (rs, index) -> new SelectionSchemeRow(rs.getString(1), rs.getString(2),
                        support.form(rs.getString(3)), rs.getInt(4), rs.getInt(5), support.instant(rs, 6),
                        support.instant(rs, 7), support.instant(rs, 8)), userId, clientKey);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private BrowsingRow browsingRow(long userId, String itemKey, boolean forUpdate) {
        List<BrowsingRow> rows = jdbc.query("""
                SELECT item_key,school_name,record_key,major_name,viewed_at
                  FROM user_browsing_history WHERE user_id=? AND item_key=? """ + (forUpdate ? " FOR UPDATE" : ""),
                (rs, index) -> new BrowsingRow(rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getString(4), support.instant(rs, 5)), userId, itemKey);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private Instant clearedAt(long userId) {
        List<Instant> rows = jdbc.query("SELECT history_cleared_at FROM user_workspace_state WHERE user_id=?",
                (rs, index) -> support.instant(rs, 1), userId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private boolean sameComparison(ComparisonSchemeRow row, String title, List<ComparisonRef> entries) {
        return Objects.equals(row.title(), title) && Objects.equals(row.entries(), entries);
    }

    private Object comparisonView(ComparisonSchemeRow row) {
        List<Validation> validation = resolver.validate(row.entries());
        return new ComparisonService.Scheme(row.clientKey(), row.title(), row.entries(), row.revision(),
                row.createdAt(), row.updatedAt(), ComparisonRefResolver.hasDifferences(validation), validation);
    }

    private Object selectionView(SelectionSchemeRow row) {
        return new SelectionSchemeService.Scheme(row.clientKey(), row.title(), row.form(), row.count(),
                row.revision(), row.createdAt(), row.updatedAt());
    }

    private Object stateView(StateRow row) {
        List<Validation> validation = resolver.validate(row.selected());
        return new ComparisonService.State(row.selected(), row.revision(), row.updatedAt(), validation);
    }

    private static ItemResult result(String category, String clientKey, String status, boolean imported,
                                     Integer revision, boolean stale, String message,
                                     List<Validation> differences, Object current) {
        return new ItemResult(category, clientKey, status, imported, revision, stale, message,
                differences == null ? List.of() : differences, current);
    }

    private static Summary summary(List<ItemResult> results) {
        int ready = 0, imported = 0, identical = 0, conflict = 0, dataChanged = 0, limit = 0, invalid = 0, deleted = 0, cleared = 0;
        for (ItemResult result : results) {
            switch (result.status()) {
                case "READY" -> ready++;
                case "IMPORTED" -> imported++;
                case "IDENTICAL" -> identical++;
                case "CONFLICT" -> conflict++;
                case "DATA_CHANGED" -> dataChanged++;
                case "LIMIT" -> limit++;
                case "INVALID" -> invalid++;
                case "DELETED" -> deleted++;
                case "CLEARED" -> cleared++;
                default -> { }
            }
        }
        return new Summary(ready, imported, identical, conflict, dataChanged, limit, invalid, deleted, cleared);
    }

    private static String mode(String value) {
        if (value == null || value.isBlank()) return CURRENT_ONLY;
        if (!MODES.contains(value)) throw new BusinessException(HttpStatus.BAD_REQUEST, "不支持的导入模式。");
        return value;
    }

    private static int selectionCount(Integer value) {
        int count = value == null ? 0 : value;
        if (count < 0 || count > 10000) throw new BusinessException(HttpStatus.BAD_REQUEST, "择校方案数量超出允许范围。");
        return count;
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }
}

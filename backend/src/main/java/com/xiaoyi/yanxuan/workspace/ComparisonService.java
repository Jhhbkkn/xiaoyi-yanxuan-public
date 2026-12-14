package com.xiaoyi.yanxuan.workspace;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.xiaoyi.yanxuan.common.BusinessException;
import com.xiaoyi.yanxuan.common.ConflictException;
import com.xiaoyi.yanxuan.workspace.ComparisonRefResolver.Validation;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ComparisonService {
    private final JdbcTemplate jdbc;
    private final WorkspaceSupport support;
    private final ComparisonRefResolver resolver;

    public ComparisonService(JdbcTemplate jdbc, WorkspaceSupport support, ComparisonRefResolver resolver) {
        this.jdbc = jdbc;
        this.support = support;
        this.resolver = resolver;
    }

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record State(List<ComparisonRef> selected, int revision, Instant updatedAt,
                        List<Validation> validation) {}

    public record SaveRequest(List<ComparisonRef> selected, Integer baseRevision) {}

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Scheme(String clientKey, String title, List<ComparisonRef> entries, int revision,
                         Instant createdAt, Instant updatedAt, boolean stale, List<Validation> validation) {}

    public record CreateRequest(String clientKey, String title, List<ComparisonRef> entries, Instant createdAt) {}

    public record UpdateRequest(String title, List<ComparisonRef> entries, Integer baseRevision) {}

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record DeleteResult(String clientKey, boolean deleted, Integer revision) {}

    private record StateRow(List<ComparisonRef> selected, int revision, Instant updatedAt) {}

    private record SchemeRow(String clientKey, String title, List<ComparisonRef> entries, int revision,
                             Instant createdAt, Instant updatedAt, Instant deletedAt) {}

    @Transactional(readOnly = true)
    public State state(long userId) {
        StateRow row = readState(userId, false);
        if (row == null) return new State(List.of(), 0, null, List.of());
        return new State(row.selected(), row.revision(), row.updatedAt(), resolver.validate(row.selected()));
    }

    @Transactional
    public State saveState(long userId, SaveRequest request) {
        List<ComparisonRef> selected = request == null || request.selected() == null ? List.of() : request.selected();
        support.requireRefs(selected);
        List<Validation> validations = resolver.validate(selected);
        support.lock(userId);
        StateRow current = readState(userId, true);
        Integer baseRevision = request == null ? null : request.baseRevision();

        if (current == null) {
            if (baseRevision != null && baseRevision != 0) {
                throw revisionConflict(new State(List.of(), 0, null, List.of()));
            }
            if (selected.isEmpty()) return new State(List.of(), 0, null, List.of());
            if (ComparisonRefResolver.hasDifferences(validations)) {
                throw dataChanged(new State(List.of(), 0, null, List.of()), validations);
            }
            Instant now = support.now();
            try {
                jdbc.update("""
                        INSERT INTO user_workspace_state(user_id, comparison_current_json, comparison_revision, updated_at)
                        VALUES(?,?,?,?)
                        """, userId, support.refsJson(selected), 1, support.timestamp(now));
            } catch (DuplicateKeyException race) {
                StateRow latest = readState(userId, true);
                throw revisionConflict(toState(latest));
            }
            return new State(selected, 1, now, validations);
        }

        State currentState = toState(current);
        if (baseRevision == null || baseRevision != current.revision()) {
            throw revisionConflict(currentState);
        }
        if (selected.equals(current.selected())) {
            return currentState;
        }
        if (ComparisonRefResolver.hasDifferences(validations)) {
            throw dataChanged(currentState, validations);
        }
        Instant now = support.now();
        int updated = jdbc.update("""
                UPDATE user_workspace_state
                   SET comparison_current_json=?, comparison_revision=comparison_revision+1, updated_at=?
                 WHERE user_id=? AND comparison_revision=?
                """, support.refsJson(selected), support.timestamp(now), userId, current.revision());
        if (updated == 0) {
            throw revisionConflict(toState(readState(userId, true)));
        }
        return new State(selected, current.revision() + 1, now, validations);
    }

    @Transactional(readOnly = true)
    public List<Scheme> schemes(long userId) {
        return jdbc.query("""
                SELECT client_key,title,entries_json,revision,created_at,updated_at,deleted_at
                  FROM user_comparison_scheme
                 WHERE user_id=? AND deleted_at IS NULL
                 ORDER BY created_at DESC, client_key
                """, (rs, index) -> readScheme(rs.getString(1), rs.getString(2), rs.getString(3),
                rs.getInt(4), support.instant(rs, 5), support.instant(rs, 6), support.instant(rs, 7)), userId)
                .stream().map(this::schemeView).toList();
    }

    @Transactional(readOnly = true)
    public Scheme scheme(long userId, String clientKey) {
        SchemeRow row = readSchemeRow(userId, clientKey, false);
        if (row == null) throw new BusinessException(HttpStatus.NOT_FOUND, "方案不存在或不属于当前账号。");
        if (row.deletedAt() != null) throw deleted(clientKey, row.revision());
        return schemeView(row);
    }

    @Transactional
    public Scheme create(long userId, CreateRequest request) {
        String clientKey = support.clientKey(request == null ? null : request.clientKey());
        String title = support.title(request == null ? null : request.title());
        List<ComparisonRef> entries = request == null ? null : request.entries();
        support.requireSchemeEntries(entries);
        Instant createdAt = support.createdAt(request == null ? null : request.createdAt());
        List<Validation> validations = resolver.validate(entries);
        support.lock(userId);
        SchemeRow existing = readSchemeRow(userId, clientKey, true);
        if (existing != null) {
            if (existing.deletedAt() != null) throw deleted(clientKey, existing.revision());
            if (sameContent(existing, title, entries)) return schemeView(existing);
            throw revisionConflict(schemeView(existing));
        }
        int count = support.count("SELECT COUNT(*) FROM user_comparison_scheme WHERE user_id=? AND deleted_at IS NULL", userId);
        if (count >= support.properties().maxComparisonSchemes())
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "命名对比方案最多 " + support.properties().maxComparisonSchemes() + " 组。");
        if (ComparisonRefResolver.hasDifferences(validations)) {
            throw dataChanged((Scheme) null, validations);
        }
        Instant now = support.now();
        jdbc.update("""
                INSERT INTO user_comparison_scheme(user_id,client_key,title,entries_json,revision,created_at,updated_at)
                VALUES(?,?,?,?,?,?,?)
                """, userId, clientKey, title, support.refsJson(entries), 0,
                support.timestamp(createdAt), support.timestamp(now));
        return new Scheme(clientKey, title, entries, 0, createdAt, now, false, validations);
    }

    @Transactional
    public Scheme update(long userId, String clientKey, UpdateRequest request) {
        String key = support.clientKey(clientKey);
        String title = support.title(request == null ? null : request.title());
        List<ComparisonRef> entries = request == null ? null : request.entries();
        support.requireSchemeEntries(entries);
        List<Validation> validations = resolver.validate(entries);
        support.lock(userId);
        SchemeRow existing = readSchemeRow(userId, key, true);
        if (existing == null) throw deleted(key, null);
        if (existing.deletedAt() != null) throw deleted(key, existing.revision());
        Integer baseRevision = request == null ? null : request.baseRevision();
        if (baseRevision == null || baseRevision != existing.revision())
            throw revisionConflict(schemeView(existing));
        if (sameContent(existing, title, entries)) return schemeView(existing);
        if (ComparisonRefResolver.hasDifferences(validations)) {
            throw dataChanged(schemeView(existing), validations);
        }
        Instant now = support.now();
        int updated = jdbc.update("""
                UPDATE user_comparison_scheme
                   SET title=?, entries_json=?, revision=revision+1, updated_at=?
                 WHERE user_id=? AND client_key=? AND revision=? AND deleted_at IS NULL
                """, title, support.refsJson(entries), support.timestamp(now), userId, key, existing.revision());
        if (updated == 0) throw revisionConflict(schemeView(readSchemeRow(userId, key, true)));
        return new Scheme(key, title, entries, existing.revision() + 1, existing.createdAt(), now, false, validations);
    }

    @Transactional
    public DeleteResult delete(long userId, String clientKey, Integer baseRevision) {
        String key = support.clientKey(clientKey);
        support.lock(userId);
        SchemeRow existing = readSchemeRow(userId, key, true);
        if (existing == null) return new DeleteResult(key, true, null);
        if (existing.deletedAt() != null) return new DeleteResult(key, true, existing.revision());
        if (baseRevision == null || baseRevision != existing.revision())
            throw revisionConflict(schemeView(existing));
        Instant now = support.now();
        int updated = jdbc.update("""
                UPDATE user_comparison_scheme
                   SET deleted_at=?, revision=revision+1, updated_at=?
                 WHERE user_id=? AND client_key=? AND revision=? AND deleted_at IS NULL
                """, support.timestamp(now), support.timestamp(now), userId, key, existing.revision());
        if (updated == 0) throw revisionConflict(schemeView(readSchemeRow(userId, key, true)));
        return new DeleteResult(key, true, existing.revision() + 1);
    }

    private StateRow readState(long userId, boolean forUpdate) {
        List<StateRow> rows = jdbc.query("""
                SELECT comparison_current_json, comparison_revision, updated_at
                  FROM user_workspace_state WHERE user_id=? """ + (forUpdate ? " FOR UPDATE" : ""),
                (rs, index) -> new StateRow(support.refs(rs.getString(1)), rs.getInt(2), support.instant(rs, 3)),
                userId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private SchemeRow readSchemeRow(long userId, String clientKey, boolean forUpdate) {
        List<SchemeRow> rows = jdbc.query("""
                SELECT client_key,title,entries_json,revision,created_at,updated_at,deleted_at
                  FROM user_comparison_scheme
                 WHERE user_id=? AND client_key=? """ + (forUpdate ? " FOR UPDATE" : ""),
                (rs, index) -> readScheme(rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getInt(4), support.instant(rs, 5), support.instant(rs, 6), support.instant(rs, 7)),
                userId, clientKey);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private SchemeRow readScheme(String clientKey, String title, String entriesJson, int revision,
                                 Instant createdAt, Instant updatedAt, Instant deletedAt) {
        return new SchemeRow(clientKey, title, support.refs(entriesJson), revision, createdAt, updatedAt, deletedAt);
    }

    private Scheme schemeView(SchemeRow row) {
        if (row == null) throw deleted(null, null);
        List<Validation> validations = resolver.validate(row.entries());
        return new Scheme(row.clientKey(), row.title(), row.entries(), row.revision(), row.createdAt(),
                row.updatedAt(), ComparisonRefResolver.hasDifferences(validations), validations);
    }

    private static boolean sameContent(SchemeRow row, String title, List<ComparisonRef> entries) {
        return Objects.equals(row.title(), title) && Objects.equals(row.entries(), entries);
    }

    private State toState(StateRow row) {
        if (row == null) return new State(List.of(), 0, null, List.of());
        return new State(row.selected(), row.revision(), row.updatedAt(), resolver.validate(row.selected()));
    }

    private static ConflictException revisionConflict(State current) {
        return new ConflictException("当前对比已在其他设备更新，请刷新后重试。",
                new WorkspaceConflict("REVISION_CONFLICT", null, current.revision(), current, List.of()));
    }

    private static ConflictException revisionConflict(Scheme current) {
        return new ConflictException("方案已在其他设备更新，请核对后重试。",
                new WorkspaceConflict("REVISION_CONFLICT", current.clientKey(), current.revision(), current, List.of()));
    }

    private static ConflictException dataChanged(State current, List<Validation> validations) {
        return new ConflictException("选中条目资料已变化，请核对后再保存。",
                new WorkspaceConflict("DATA_CHANGED", null, current == null ? null : current.revision(),
                        current, ComparisonRefResolver.differences(validations)));
    }

    private static ConflictException dataChanged(Scheme current, List<Validation> validations) {
        return new ConflictException("方案条目资料已变化，请核对后再保存。",
                new WorkspaceConflict("DATA_CHANGED", current == null ? null : current.clientKey(),
                        current == null ? null : current.revision(), current,
                        ComparisonRefResolver.differences(validations)));
    }

    private static ConflictException deleted(String clientKey, Integer revision) {
        return new ConflictException("方案已在当前账号中删除。",
                new WorkspaceConflict("DELETED", clientKey, revision, null, List.of()));
    }
}

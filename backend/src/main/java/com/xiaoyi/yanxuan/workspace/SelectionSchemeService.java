package com.xiaoyi.yanxuan.workspace;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.xiaoyi.yanxuan.common.BusinessException;
import com.xiaoyi.yanxuan.common.ConflictException;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SelectionSchemeService {
    private final JdbcTemplate jdbc;
    private final WorkspaceSupport support;

    public SelectionSchemeService(JdbcTemplate jdbc, WorkspaceSupport support) {
        this.jdbc = jdbc;
        this.support = support;
    }

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Scheme(String clientKey, String title, JsonNode form, int count, int revision,
                         Instant createdAt, Instant updatedAt) {}

    public record CreateRequest(String clientKey, String title, JsonNode form, Integer count, Instant createdAt) {}

    public record UpdateRequest(String title, JsonNode form, Integer count, Integer baseRevision) {}

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record DeleteResult(String clientKey, boolean deleted, Integer revision) {}

    private record SchemeRow(String clientKey, String title, String formJson, int count, int revision,
                             Instant createdAt, Instant updatedAt, Instant deletedAt) {}

    @Transactional(readOnly = true)
    public List<Scheme> schemes(long userId) {
        return jdbc.query("""
                SELECT client_key,title,form_json,candidate_count,revision,created_at,updated_at,deleted_at
                  FROM user_selection_scheme
                 WHERE user_id=? AND deleted_at IS NULL
                 ORDER BY created_at DESC, client_key
                """, (rs, index) -> readScheme(rs.getString(1), rs.getString(2), rs.getString(3),
                rs.getInt(4), rs.getInt(5), support.instant(rs, 6), support.instant(rs, 7),
                support.instant(rs, 8)), userId).stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public Scheme scheme(long userId, String clientKey) {
        SchemeRow row = readSchemeRow(userId, clientKey, false);
        if (row == null) throw new BusinessException(HttpStatus.NOT_FOUND, "择校方案不存在或不属于当前账号。");
        if (row.deletedAt() != null) throw deleted(clientKey, row.revision());
        return view(row);
    }

    @Transactional
    public Scheme create(long userId, CreateRequest request) {
        String clientKey = support.clientKey(request == null ? null : request.clientKey());
        String title = support.title(request == null ? null : request.title());
        JsonNode form = request == null ? null : request.form();
        String formJson = support.formJson(form);
        int count = count(request == null ? null : request.count());
        Instant createdAt = support.createdAt(request == null ? null : request.createdAt());
        support.lock(userId);
        SchemeRow existing = readSchemeRow(userId, clientKey, true);
        if (existing != null) {
            if (existing.deletedAt() != null) throw deleted(clientKey, existing.revision());
            if (sameContent(existing, title, form, count)) return view(existing);
            throw revisionConflict(view(existing));
        }
        int total = support.count("SELECT COUNT(*) FROM user_selection_scheme WHERE user_id=? AND deleted_at IS NULL", userId);
        if (total >= support.properties().maxSelectionSchemes())
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "命名择校方案最多 " + support.properties().maxSelectionSchemes() + " 组。");
        Instant now = support.now();
        jdbc.update("""
                INSERT INTO user_selection_scheme(user_id,client_key,title,form_json,candidate_count,revision,created_at,updated_at)
                VALUES(?,?,?,?,?,?,?,?)
                """, userId, clientKey, title, formJson, count, 0, support.timestamp(createdAt), support.timestamp(now));
        return new Scheme(clientKey, title, form, count, 0, createdAt, now);
    }

    @Transactional
    public Scheme update(long userId, String clientKey, UpdateRequest request) {
        String key = support.clientKey(clientKey);
        String title = support.title(request == null ? null : request.title());
        JsonNode form = request == null ? null : request.form();
        String formJson = support.formJson(form);
        int count = count(request == null ? null : request.count());
        support.lock(userId);
        SchemeRow existing = readSchemeRow(userId, key, true);
        if (existing == null) throw deleted(key, null);
        if (existing.deletedAt() != null) throw deleted(key, existing.revision());
        Integer baseRevision = request == null ? null : request.baseRevision();
        if (baseRevision == null || baseRevision != existing.revision())
            throw revisionConflict(view(existing));
        if (sameContent(existing, title, form, count)) return view(existing);
        Instant now = support.now();
        int updated = jdbc.update("""
                UPDATE user_selection_scheme
                   SET title=?, form_json=?, candidate_count=?, revision=revision+1, updated_at=?
                 WHERE user_id=? AND client_key=? AND revision=? AND deleted_at IS NULL
                """, title, formJson, count, support.timestamp(now), userId, key, existing.revision());
        if (updated == 0) throw revisionConflict(view(readSchemeRow(userId, key, true)));
        return new Scheme(key, title, form, count, existing.revision() + 1, existing.createdAt(), now);
    }

    @Transactional
    public DeleteResult delete(long userId, String clientKey, Integer baseRevision) {
        String key = support.clientKey(clientKey);
        support.lock(userId);
        SchemeRow existing = readSchemeRow(userId, key, true);
        if (existing == null) return new DeleteResult(key, true, null);
        if (existing.deletedAt() != null) return new DeleteResult(key, true, existing.revision());
        if (baseRevision == null || baseRevision != existing.revision())
            throw revisionConflict(view(existing));
        Instant now = support.now();
        int updated = jdbc.update("""
                UPDATE user_selection_scheme
                   SET deleted_at=?, revision=revision+1, updated_at=?
                 WHERE user_id=? AND client_key=? AND revision=? AND deleted_at IS NULL
                """, support.timestamp(now), support.timestamp(now), userId, key, existing.revision());
        if (updated == 0) throw revisionConflict(view(readSchemeRow(userId, key, true)));
        return new DeleteResult(key, true, existing.revision() + 1);
    }

    private SchemeRow readSchemeRow(long userId, String clientKey, boolean forUpdate) {
        List<SchemeRow> rows = jdbc.query("""
                SELECT client_key,title,form_json,candidate_count,revision,created_at,updated_at,deleted_at
                  FROM user_selection_scheme
                 WHERE user_id=? AND client_key=? """ + (forUpdate ? " FOR UPDATE" : ""),
                (rs, index) -> readScheme(rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getInt(4), rs.getInt(5), support.instant(rs, 6), support.instant(rs, 7),
                        support.instant(rs, 8)), userId, clientKey);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private SchemeRow readScheme(String clientKey, String title, String formJson, int count, int revision,
                                 Instant createdAt, Instant updatedAt, Instant deletedAt) {
        return new SchemeRow(clientKey, title, formJson, count, revision, createdAt, updatedAt, deletedAt);
    }

    private Scheme view(SchemeRow row) {
        return new Scheme(row.clientKey(), row.title(), support.form(row.formJson()), row.count(),
                row.revision(), row.createdAt(), row.updatedAt());
    }

    private boolean sameContent(SchemeRow row, String title, JsonNode form, int count) {
        return Objects.equals(row.title(), title) && Objects.equals(support.form(row.formJson()), form)
                && row.count() == count;
    }

    private int count(Integer value) {
        int count = value == null ? 0 : value;
        if (count < 0 || count > 10000) throw new BusinessException(HttpStatus.BAD_REQUEST, "择校方案数量超出允许范围。");
        return count;
    }

    private static ConflictException revisionConflict(Scheme current) {
        return new ConflictException("择校方案已在其他设备更新，请核对后重试。",
                new WorkspaceConflict("REVISION_CONFLICT", current.clientKey(), current.revision(), current, List.of()));
    }

    private static ConflictException deleted(String clientKey, Integer revision) {
        return new ConflictException("择校方案已在当前账号中删除。",
                new WorkspaceConflict("DELETED", clientKey, revision, null, List.of()));
    }
}

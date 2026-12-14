package com.xiaoyi.yanxuan.workspace;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.xiaoyi.yanxuan.common.BusinessException;
import com.xiaoyi.yanxuan.common.ConflictException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BrowsingService {
    private final JdbcTemplate jdbc;
    private final WorkspaceSupport support;

    public BrowsingService(JdbcTemplate jdbc, WorkspaceSupport support) {
        this.jdbc = jdbc;
        this.support = support;
    }

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Record(String itemKey, String school, String majorId, String major, Instant viewedAt) {}

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Listing(List<Record> records, Instant clearedAt, Boolean dropped, int revision) {}

    public record UpsertRequest(String itemKey, String school, String majorId, String major, Instant viewedAt, Integer baseRevision) {}

    public record ClearResult(Instant clearedAt, int revision) {}

    private record Row(String itemKey, String school, String majorId, String major, Instant viewedAt) {}

    @Transactional(readOnly = true)
    public Listing list(long userId) {
        return listing(userId, null);
    }

    @Transactional
    public Listing upsert(long userId, UpsertRequest request) {
        if (request == null) throw new BusinessException(HttpStatus.BAD_REQUEST, "缺少浏览记录内容。");
        String school = request.school();
        support.requireText(school, 100, "院校名称");
        String majorId = request.majorId();
        if (majorId != null && majorId.length() > 64) throw new BusinessException(HttpStatus.BAD_REQUEST, "专业记录 ID 过长。");
        String major = request.major();
        if (major != null && major.length() > 300) throw new BusinessException(HttpStatus.BAD_REQUEST, "专业名称过长。");
        String itemKey = support.itemKey(request.itemKey(), school, majorId);
        Instant eventAt = support.viewedAt(request.viewedAt());
        support.lock(userId);
        checkRevision(userId, request.baseRevision());
        Instant clearedAt = clearedAt(userId);
        if (clearedAt != null && eventAt.isBefore(clearedAt)) {
            return listing(userId, true);
        }
        List<Row> existing = readRow(userId, itemKey, true);
        if (existing.isEmpty()) {
            jdbc.update("""
                    INSERT INTO user_browsing_history(user_id,item_key,school_name,record_key,major_name,viewed_at)
                    VALUES(?,?,?,?,?,?)
                    """, userId, itemKey, school, majorId == null ? "" : majorId, major, support.timestamp(eventAt));
        } else if (eventAt.isAfter(existing.get(0).viewedAt())) {
            jdbc.update("""
                    UPDATE user_browsing_history SET school_name=?, record_key=?, major_name=?, viewed_at=?
                     WHERE user_id=? AND item_key=?
                    """, school, majorId == null ? "" : majorId, major, support.timestamp(eventAt), userId, itemKey);
        }
        trim(userId);
        bump(userId);
        return listing(userId, false);
    }

    @Transactional
    public Listing delete(long userId, String itemKey, Integer baseRevision) {
        support.requireText(itemKey, 160, "浏览条目标识");
        support.lock(userId);
        checkRevision(userId, baseRevision);
        jdbc.update("DELETE FROM user_browsing_history WHERE user_id=? AND item_key=?", userId, itemKey);
        bump(userId);
        return list(userId);
    }

    @Transactional
    public ClearResult clear(long userId, Integer baseRevision) {
        support.lock(userId);
        checkRevision(userId, baseRevision);
        Instant now = support.now();
        int updated = jdbc.update("UPDATE user_workspace_state SET history_cleared_at=?, updated_at=? WHERE user_id=?",
                support.timestamp(now), support.timestamp(now), userId);
        if (updated == 0) {
            jdbc.update("""
                    INSERT INTO user_workspace_state(user_id,comparison_current_json,comparison_revision,history_cleared_at,updated_at)
                    VALUES(?,?,?,?,?)
                    """, userId, "[]", 0, support.timestamp(now), support.timestamp(now));
        }
        jdbc.update("DELETE FROM user_browsing_history WHERE user_id=?", userId);
        bump(userId);
        return new ClearResult(now, revision(userId));
    }

    @Transactional(readOnly = true)
    public Instant clearedAt(long userId) {
        List<Instant> rows = jdbc.query("SELECT history_cleared_at FROM user_workspace_state WHERE user_id=?",
                (rs, index) -> support.instant(rs, 1), userId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Transactional(readOnly = true)
    public List<Record> records(long userId) {
        return jdbc.query("""
                SELECT item_key,school_name,record_key,major_name,viewed_at
                  FROM user_browsing_history
                 WHERE user_id=?
                 ORDER BY viewed_at DESC, item_key
                """, (rs, index) -> new Record(rs.getString(1), rs.getString(2),
                emptyToNull(rs.getString(3)), rs.getString(4), support.instant(rs, 5)), userId);
    }

    private List<Row> readRow(long userId, String itemKey, boolean forUpdate) {
        return jdbc.query("""
                SELECT item_key,school_name,record_key,major_name,viewed_at
                  FROM user_browsing_history WHERE user_id=? AND item_key=? """ + (forUpdate ? " FOR UPDATE" : ""),
                (rs, index) -> new Row(rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getString(4), support.instant(rs, 5)), userId, itemKey);
    }

    private void trim(long userId) {
        int limit = support.properties().browsingLimit();
        List<String> keep = jdbc.queryForList("""
                SELECT item_key FROM user_browsing_history WHERE user_id=?
                 ORDER BY viewed_at DESC, item_key LIMIT ?
                """, String.class, userId, limit);
        if (keep.size() < limit) return;
        if (keep.isEmpty()) {
            jdbc.update("DELETE FROM user_browsing_history WHERE user_id=?", userId);
            return;
        }
        String placeholders = String.join(",", java.util.Collections.nCopies(keep.size(), "?"));
        List<Object> args = new ArrayList<>();
        args.add(userId);
        args.addAll(keep);
        jdbc.update("DELETE FROM user_browsing_history WHERE user_id=? AND item_key NOT IN (" + placeholders + ")",
                args.toArray());
    }

    public int revision(long userId) {
        var rows=jdbc.queryForList("SELECT history_revision FROM user_workspace_state WHERE user_id=?",Integer.class,userId);
        return rows.isEmpty()?0:rows.get(0);
    }
    private Listing listing(long userId,Boolean dropped) {return new Listing(records(userId),clearedAt(userId),dropped,revision(userId));}
    public void checkRevision(long userId,Integer base) {
        int current=revision(userId);
        if(base==null||base!=current)throw new ConflictException("浏览记录已在另一处更新，本机待同步操作已保留。",
            new WorkspaceConflict("REVISION_CONFLICT",null,current,listing(userId,null),List.of()));
    }
    public void bump(long userId) {
        int count=jdbc.update("UPDATE user_workspace_state SET history_revision=history_revision+1 WHERE user_id=?",userId);
        if(count==0)jdbc.update("INSERT INTO user_workspace_state(user_id,comparison_current_json,comparison_revision,history_revision) VALUES(?,'[]',0,1)",userId);
    }

    private static String emptyToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}

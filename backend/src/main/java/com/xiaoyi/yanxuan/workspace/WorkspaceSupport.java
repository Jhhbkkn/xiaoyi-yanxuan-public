package com.xiaoyi.yanxuan.workspace;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xiaoyi.yanxuan.common.BusinessException;
import com.xiaoyi.yanxuan.config.WorkspaceProperties;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Shared validation, JSON and locking helpers for account workspace writes. */
@Component
public class WorkspaceSupport {
    private static final int MAX_FORM_BYTES = 32 * 1024;
    private static final int MAX_REFS_BYTES = 16 * 1024;
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final WorkspaceProperties properties;

    public WorkspaceSupport(JdbcTemplate jdbc, ObjectMapper mapper, WorkspaceProperties properties) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.properties = properties;
    }

    public WorkspaceProperties properties() {
        return properties;
    }

    public void lock(long userId) {
        // Serializes first writes, limits and revision retries for one account.
        jdbc.queryForObject("SELECT id FROM app_user WHERE id=? FOR UPDATE", Long.class, userId);
    }

    public List<ComparisonRef> refs(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            List<ComparisonRef> value = mapper.readValue(json, new TypeReference<>() {});
            return value == null ? List.of() : value;
        } catch (Exception error) {
            throw new IllegalStateException("方案条目格式错误", error);
        }
    }

    public String refsJson(List<ComparisonRef> refs) {
        try {
            byte[] bytes = mapper.writeValueAsBytes(refs == null ? List.of() : refs);
            if (bytes.length > MAX_REFS_BYTES) throw badRequest("对比条目内容过长。");
            return new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
        } catch (BusinessException error) {
            throw error;
        } catch (Exception error) {
            throw new IllegalStateException("方案条目序列化失败", error);
        }
    }

    public JsonNode form(String json) {
        if (json == null || json.isBlank()) return mapper.createObjectNode();
        try {
            return mapper.readTree(json);
        } catch (Exception error) {
            throw new IllegalStateException("择校方案格式错误", error);
        }
    }

    public String formJson(JsonNode form) {
        if (form == null || !form.isObject()) throw badRequest("择校方案内容必须为对象。");
        try {
            byte[] bytes = mapper.writeValueAsBytes(form);
            if (bytes.length > MAX_FORM_BYTES) throw badRequest("择校方案内容过长。");
            return new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
        } catch (BusinessException error) {
            throw error;
        } catch (Exception error) {
            throw new IllegalStateException("择校方案序列化失败", error);
        }
    }

    public void requireRefs(List<ComparisonRef> refs) {
        if (refs == null) throw badRequest("请提供对比条目。");
        if (refs.size() > properties.maxComparisonEntries())
            throw badRequest("当前对比最多 " + properties.maxComparisonEntries() + " 个条目。");
        Map<String, Integer> seen = new LinkedHashMap<>();
        for (int index = 0; index < refs.size(); index++) {
            ComparisonRef ref = refs.get(index);
            if (ref == null) throw badRequest("对比条目不能为空。");
            requireText(ref.school(), 300, "院校名称");
            requireText(ref.college(), 300, "学院名称");
            if (ref.campus() != null && ref.campus().length() > 300) throw badRequest("校区名称过长。");
            requireText(ref.majorId(), 300, "专业记录 ID");
            requireYear(ref.dataYear(), "录取资料年份");
            requireYear(ref.planYear(), "计划年份");
            Integer previous = seen.putIfAbsent(ref.identityKey(), index);
            if (previous != null)
                throw badRequest("第 " + (previous + 1) + " 项与第 " + (index + 1) + " 项为同一专业，请勿重复选择。");
        }
    }

    public void requireSchemeEntries(List<ComparisonRef> entries) {
        requireRefs(entries);
        if (entries.isEmpty()) throw badRequest("命名方案至少需要 1 个条目。");
    }

    public String title(String value) {
        if (value == null) throw badRequest("请填写方案名称。");
        String title = value.trim();
        if (title.isEmpty() || title.length() > 60) throw badRequest("方案名称需为 1–60 个字符。");
        return title;
    }

    public String clientKey(String value) {
        if (value == null || value.isBlank() || value.length() > 64)
            throw badRequest("方案标识无效或过长。");
        return value;
    }

    public String itemKey(String value, String school, String majorId) {
        String key = value;
        if (key == null || key.isBlank()) {
            key = majorId != null && !majorId.isBlank() ? "major:" + majorId : "school:" + school;
        }
        if (key.isBlank() || key.length() > 160) throw badRequest("浏览条目标识无效或过长。");
        return key;
    }

    /** Timestamps are stored with millisecond precision, so responses use the same resolution. */
    public Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }

    public Instant createdAt(Instant value) {
        Instant now = now();
        Instant result = value == null ? now : value;
        if (result.isBefore(Instant.parse("2000-01-01T00:00:00Z"))
                || result.isAfter(now.plus(Duration.ofMinutes(5))))
            throw badRequest("方案创建时间无效。");
        return result.truncatedTo(ChronoUnit.MILLIS);
    }

    public Instant viewedAt(Instant value) {
        Instant now = now();
        Instant result = value == null ? now : value;
        if (result.isBefore(Instant.parse("2000-01-01T00:00:00Z"))
                || result.isAfter(now.plus(Duration.ofMinutes(5))))
            throw badRequest("浏览时间无效。");
        return result.truncatedTo(ChronoUnit.MILLIS);
    }

    public void requireText(String value, int max, String label) {
        if (value == null || value.isBlank() || value.length() > max)
            throw badRequest(label + "为空或过长。");
    }

    public void requireYear(Integer year, String label) {
        if (year != null && (year < 2000 || year > 2099)) throw badRequest(label + "必须为有效的四位年份。");
    }

    public int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    public Timestamp timestamp(Instant value) {
        return value == null ? null : Timestamp.from(value);
    }

    public Instant instant(Timestamp value) {
        return value == null ? null : value.toInstant();
    }

    public Instant instant(ResultSet rs, int index) throws SQLException {
        return instant(rs.getTimestamp(index));
    }

    public List<ComparisonRef> parseList(String json) {
        return new ArrayList<>(refs(json));
    }

    private static BusinessException badRequest(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, message);
    }
}

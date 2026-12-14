package com.xiaoyi.yanxuan.profile;

import com.xiaoyi.yanxuan.common.BusinessException;
import com.xiaoyi.yanxuan.profile.dto.ProfileData;
import com.xiaoyi.yanxuan.profile.dto.ProfileResponse;
import com.xiaoyi.yanxuan.security.UserPrincipal;
import java.time.Year;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfileService {
    private static final List<String> AVATARS = List.of("bunny-cap", "book", "star", "flower", "bunny",
            "rabbit-bow", "laptop", "milk-tea", "reading");
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public ProfileService(JdbcTemplate jdbc, ObjectMapper json) { this.jdbc = jdbc; this.json = json; }

    @Transactional(readOnly = true)
    public ProfileResponse get(UserPrincipal user) {
        List<ProfileData> rows = jdbc.query("""
                SELECT p.*, g.exam_year, g.apply_type, g.study_mode, g.target_major, g.target_region, g.target_school
                FROM user_profile p LEFT JOIN user_exam_goal g ON g.user_id = p.user_id WHERE p.user_id = ?
                """, (rs, index) -> new ProfileData(rs.getString("nickname"), rs.getString("motto"),
                rs.getString("gender"), rs.getString("birth_year"), rs.getString("avatar_key"),
                rs.getString("fallback_avatar_key"), rs.getString("school"), rs.getString("major"),
                rs.getString("identity"), rs.getString("degree"), rs.getString("education_type"),
                rs.getString("graduation_year"), rs.getString("exam_year"),
                rs.getString("apply_type"), rs.getString("study_mode"), readChoices(rs.getString("target_major")),
                readChoices(rs.getString("target_region")), readChoices(rs.getString("target_school"))), user.id());
        if (!rows.isEmpty()) return new ProfileResponse(true, rows.get(0));
        String name = user.displayName() == null ? "" : user.displayName().strip();
        if (name.contains("@") || name.matches("1[0-9]{10}")) name = "";
        // Stable across devices even before the first save. Only the avatar key is stored.
        String fallback = AVATARS.get(Math.floorMod(user.id().hashCode(), AVATARS.size()));
        return new ProfileResponse(false, new ProfileData(name, "", "", "", "auto", fallback,
                "", "", "", "", "", "", "", "", "", List.of(), List.of(), List.of()));
    }

    @Transactional
    public ProfileResponse save(UserPrincipal user, ProfileData data, boolean importOnly) {
        // Serializes first saves/imports for this account, including concurrent devices.
        jdbc.queryForObject("SELECT id FROM app_user WHERE id = ? FOR UPDATE", Long.class, user.id());
        ProfileResponse current = get(user);
        if (importOnly && current.saved()) return current;
        validate(data);
        ProfileData previous = current.profile();
        boolean changedGoal = !data.examYear().equals(previous.examYear()) || !data.applyType().equals(previous.applyType())
                || !data.studyMode().equals(previous.studyMode()) || !data.targetMajor().equals(previous.targetMajor())
                || !data.targetRegion().equals(previous.targetRegion()) || !data.targetSchool().equals(previous.targetSchool());
        if (!importOnly && changedGoal && (data.examYear().isEmpty() || data.examYear().equals("暂未确定")
                || data.applyType().isEmpty() || data.studyMode().isEmpty())) fail("请填写考研年份、报考类型和学习方式");
        if (!current.saved()) {
            jdbc.update("INSERT INTO user_profile (user_id, fallback_avatar_key) VALUES (?, ?)",
                    user.id(), data.fallbackAvatar());
            jdbc.update("INSERT INTO user_exam_goal (user_id, target_major, target_region, target_school) VALUES (?, '[]', '[]', '[]')", user.id());
        }
        jdbc.update("""
                UPDATE user_profile SET nickname=?, motto=?, gender=?, birth_year=?, avatar_key=?,
                fallback_avatar_key=?, school=?, major=?, identity=?, degree=?, education_type=?,
                graduation_year=?, updated_at=CURRENT_TIMESTAMP WHERE user_id=?
                """, data.nickname(), data.motto(), data.gender(), yearOrNull(data.birthYear()), data.avatar(),
                data.fallbackAvatar(), data.school(), data.major(), data.identity(), data.degree(),
                data.educationType(), yearOrNull(data.graduation()), user.id());
        jdbc.update("""
                UPDATE user_exam_goal SET exam_year=?, apply_type=?, study_mode=?, target_major=?,
                target_region=?, target_school=?, updated_at=CURRENT_TIMESTAMP WHERE user_id=?
                """, data.examYear(), data.applyType(), data.studyMode(), writeChoices(data.targetMajor()),
                writeChoices(data.targetRegion()), writeChoices(data.targetSchool()), user.id());
        return new ProfileResponse(true, get(user).profile(), importOnly);
    }

    private List<String> readChoices(String value) {
        if (value == null || value.isBlank()) return List.of();
        if (!value.stripLeading().startsWith("[")) return List.of(value.split("[、,，;；]"));
        try { return json.readValue(value, new TypeReference<List<String>>() {}); }
        catch (Exception error) { throw new IllegalStateException("考研目标数据格式异常", error); }
    }

    private String writeChoices(List<String> values) {
        try { return json.writeValueAsString(values); }
        catch (Exception error) { throw new IllegalStateException("考研目标保存失败", error); }
    }

    private static Integer yearOrNull(String value) { return value.isEmpty() ? null : Integer.valueOf(value); }

    private static void validate(ProfileData data) {
        if (!(data.avatar().equals("auto") || data.avatar().equals("text") || AVATARS.contains(data.avatar()))
                || !AVATARS.contains(data.fallbackAvatar())) fail("请选择系统提供的头像");
        int year = Year.now().getValue();
        validateYear(data.birthYear(), year - 120, year, "出生年份超出有效范围");
        validateYear(data.graduation(), 1900, year + 20, "毕业年份超出有效范围");
        if (!data.examYear().equals("暂未确定")) validateYear(data.examYear(), 1900, year + 20, "考研年份超出有效范围");
        boolean undergraduate = List.of("本科", "硕士研究生", "博士研究生").contains(data.degree());
        if (!data.educationType().isEmpty() && (!undergraduate || !List.of("普通本科", "专升本", "自考本科", "成人教育本科", "其他").contains(data.educationType())))
            fail("请选择有效的本科教育类型");
    }

    private static void validateYear(String value, int min, int max, String message) {
        if (!value.isEmpty() && (Integer.parseInt(value) < min || Integer.parseInt(value) > max)) fail(message);
    }

    private static void fail(String message) { throw new BusinessException(HttpStatus.BAD_REQUEST, message); }
}

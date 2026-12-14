package com.xiaoyi.yanxuan.favorite;

import com.xiaoyi.yanxuan.common.BusinessException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SourceFavoriteService {
    private final JdbcTemplate jdbc;
    public SourceFavoriteService(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public record Major(String school, String id, String name, String college, boolean available) {}
    public record Favorites(List<String> schools, List<Major> majors) {}

    @Transactional(readOnly = true)
    public Favorites list(Long userId) {
        List<String> schools = jdbc.queryForList("""
                SELECT school_name FROM user_school_favorite WHERE user_id=?
                ORDER BY created_at DESC, school_name
                """, String.class, userId);
        List<Major> majors = jdbc.query("""
                SELECT f.school_name, f.record_key, m.major_name, m.college_name
                FROM user_major_favorite f LEFT JOIN source_major_record m
                  ON m.record_key=f.record_key AND m.school_name=f.school_name
                WHERE f.user_id=? ORDER BY f.created_at DESC, f.school_name, f.record_key
                """, (rs, index) -> new Major(rs.getString(1), rs.getString(2),
                rs.getString(3) == null ? "资料暂不可用" : rs.getString(3), rs.getString(4), rs.getString(3) != null), userId);
        return new Favorites(schools, majors);
    }

    @Transactional
    public Favorites school(Long userId, String school, boolean add) {
        check(school, 100); lock(userId);
        if (add) {
            if (jdbc.queryForObject("SELECT COUNT(*) FROM source_school_record WHERE school_name=?", Integer.class, school) == 0)
                throw new BusinessException(HttpStatus.NOT_FOUND, "院校不存在或资料已更新，请重新选择");
            jdbc.update("""
                    INSERT INTO user_school_favorite(user_id,school_name)
                    SELECT ?, ? WHERE NOT EXISTS
                      (SELECT 1 FROM user_school_favorite WHERE user_id=? AND school_name=?)
                    """, userId, school, userId, school);
        } else jdbc.update("DELETE FROM user_school_favorite WHERE user_id=? AND school_name=?", userId, school);
        return list(userId);
    }

    @Transactional
    public Favorites major(Long userId, String school, String recordId, boolean add) {
        check(school, 100); check(recordId, 64); lock(userId);
        if (add) {
            if (jdbc.queryForObject("SELECT COUNT(*) FROM source_major_record WHERE record_key=? AND school_name=?",
                    Integer.class, recordId, school) == 0)
                throw new BusinessException(HttpStatus.NOT_FOUND, "专业记录不存在或与院校不匹配，请重新选择");
            jdbc.update("""
                    INSERT INTO user_major_favorite(user_id,school_name,record_key)
                    SELECT ?, ?, ? WHERE NOT EXISTS
                      (SELECT 1 FROM user_major_favorite WHERE user_id=? AND school_name=? AND record_key=?)
                    """, userId, school, recordId, userId, school, recordId);
        } else jdbc.update("DELETE FROM user_major_favorite WHERE user_id=? AND school_name=? AND record_key=?", userId, school, recordId);
        return list(userId);
    }

    private void lock(Long userId) {
        // Serialize idempotent writes across tabs/devices for this account.
        jdbc.queryForObject("SELECT id FROM app_user WHERE id=? FOR UPDATE", Long.class, userId);
    }
    private void check(String value, int max) {
        if (value == null || value.isBlank() || value.length() > max)
            throw new BusinessException(HttpStatus.BAD_REQUEST, "收藏条目标识为空或过长，请重新选择");
    }
}

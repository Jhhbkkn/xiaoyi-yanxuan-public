package com.xiaoyi.yanxuan.university;

import com.github.houbb.pinyin.constant.enums.PinyinStyleEnum;
import com.github.houbb.pinyin.util.PinyinHelper;
import com.xiaoyi.yanxuan.common.ApiResponse;
import com.xiaoyi.yanxuan.university.SourceSchoolRepository.School;
import com.xiaoyi.yanxuan.common.BusinessException;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.transaction.annotation.Transactional;
import com.xiaoyi.yanxuan.common.PageResponse;

@RestController
@RequestMapping("/api/universities/source-records")
@Transactional(readOnly = true)
public class SourceSchoolController {
    private final JdbcTemplate jdbc;
    private final SourceSchoolRepository repository;
    public SourceSchoolController(JdbcTemplate jdbc, SourceSchoolRepository repository) { this.jdbc = jdbc; this.repository = repository; }
    @GetMapping
    public ApiResponse<List<School>> list() {
        return ApiResponse.ok(repository.readSchools(null));
    }
    @GetMapping("/{name}")
    public ApiResponse<School> detail(@PathVariable String name) {
        List<School> schools = repository.readSchools(name);
        if (schools.isEmpty()) throw new BusinessException(HttpStatus.NOT_FOUND, "未找到该院校");
        return ApiResponse.ok(schools.get(0));
    }
    record SchoolSummary(String name, String province, String city, boolean is985, boolean is211, boolean isDoubleFirstClass, long collegeCount, long majorCount) {}
    @GetMapping("/provinces")
    public ApiResponse<List<String>> provinces() {
        return ApiResponse.ok(jdbc.queryForList("SELECT DISTINCT province FROM source_school_record WHERE province IS NOT NULL AND province <> '' ORDER BY province", String.class));
    }
    @GetMapping("/page")
    public ApiResponse<PageResponse<SchoolSummary>> page(@RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "8") int size, @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String province, @RequestParam(defaultValue = "name") String sort,
            @RequestParam(defaultValue = "") String category) {
        int safePage = Math.max(1, page), safeSize = Math.min(50, Math.max(1, size));
        String classification = switch (category) {
            case "985" -> " AND is_985 = TRUE";
            case "211" -> " AND is_211 = TRUE AND is_985 = FALSE";
            case "double-non" -> " AND is_985 = FALSE AND is_211 = FALSE";
            case "double-first-class" -> " AND is_double_first_class = TRUE";
            default -> "";
        };
        String filter = " WHERE (? = '' OR school_name LIKE ? ESCAPE '!') AND (? = '' OR province = ?)" + classification;
        String term = keyword == null ? "" : keyword.trim();
        String like = "%" + term.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        String region = province == null ? "" : province.trim();
        String sql = "SELECT s.school_name, s.province, s.city, s.is_985, s.is_211, s.is_double_first_class, " +
                "(SELECT COUNT(*) FROM source_college_record c WHERE c.school_name=s.school_name) college_count, " +
                "(SELECT COUNT(*) FROM source_major_record m WHERE m.school_name=s.school_name) major_count " +
                "FROM source_school_record s" + filter;
        List<SchoolSummary> results = jdbc.query(sql, (rs, row) -> new SchoolSummary(rs.getString(1), rs.getString(2), rs.getString(3), rs.getBoolean(4), rs.getBoolean(5), rs.getBoolean(6), rs.getLong(7), rs.getLong(8)), term, like, region, region);
        Map<String, String> pinyinNames = new LinkedHashMap<>();
        for (SchoolSummary school : results) {
            pinyinNames.put(school.name(), PinyinHelper.toPinyin(school.name(), PinyinStyleEnum.INPUT, "")
                    .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", ""));
        }
        Comparator<SchoolSummary> nameOrder = Comparator
                .comparing((SchoolSummary school) -> pinyinNames.get(school.name()))
                .thenComparing(SchoolSummary::name);
        Comparator<SchoolSummary> order = "majors".equals(sort)
                ? Comparator.comparingLong(SchoolSummary::majorCount).reversed().thenComparing(nameOrder)
                : nameOrder;
        // 对筛选后的完整院校列表按拼音排序，再分页，保证相邻页顺序连续。
        results.sort(order);
        long total = results.size();
        int start = (int) Math.min((long) (safePage - 1) * safeSize, total);
        int end = Math.min(start + safeSize, results.size());
        return ApiResponse.ok(new PageResponse<>(results.subList(start, end), total, safePage, safeSize, (total + safeSize - 1) / safeSize));
    }

}

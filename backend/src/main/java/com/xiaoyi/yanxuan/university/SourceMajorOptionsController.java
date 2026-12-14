package com.xiaoyi.yanxuan.university;

import com.xiaoyi.yanxuan.common.ApiResponse;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/universities/source-records/major-options")
public class SourceMajorOptionsController {
    private final JdbcTemplate jdbc;

    public SourceMajorOptionsController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public record MajorOption(String name, List<String> aliases) {}
    private record SourceName(String name, String code, long count) {}

    @GetMapping
    @Transactional(readOnly = true)
    public ApiResponse<List<MajorOption>> list() {
        List<SourceName> sources = jdbc.query("""
                SELECT major_name, major_code, COUNT(*) AS records FROM source_major_record
                WHERE major_name IS NOT NULL AND TRIM(major_name) <> ''
                GROUP BY major_name, major_code ORDER BY major_name, major_code
                """, (rs, index) -> new SourceName(rs.getString(1), rs.getString(2), rs.getLong(3)));
        Map<String, LinkedHashSet<String>> aliases = new LinkedHashMap<>();
        Map<String, Long> counts = new LinkedHashMap<>();
        for (SourceName source : sources) {
            // Only the choice label is grouped. The source name, code and record stay intact.
            String name = source.name().replaceAll("[（(0-9０-９].*$", "").strip();
            if (name.isEmpty()) name = source.name().strip();
            LinkedHashSet<String> values = aliases.computeIfAbsent(name, ignored -> new LinkedHashSet<>());
            values.add(source.name().strip());
            if (source.code() != null && !source.code().isBlank()) values.add(source.code().strip());
            counts.merge(name, source.count(), Long::sum);
        }
        List<MajorOption> options = new ArrayList<>();
        aliases.forEach((name, values) -> options.add(new MajorOption(name, List.copyOf(values))));
        options.sort(Comparator.comparingLong((MajorOption option) -> counts.get(option.name())).reversed()
                .thenComparing(MajorOption::name));
        return ApiResponse.ok(options);
    }
}

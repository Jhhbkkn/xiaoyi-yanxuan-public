package com.xiaoyi.yanxuan.common;

import java.time.Instant;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/health")
public class HealthController {
    private final JdbcTemplate jdbc;
    public HealthController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> health() {
        try {
            Map<String, Object> database = jdbc.execute((ConnectionCallback<Map<String, Object>>) connection -> {
                try (var statement = connection.createStatement(); var result = statement.executeQuery("SELECT 1")) {
                    if (!result.next() || result.getInt(1) != 1) throw new java.sql.SQLException("Database probe failed");
                }
                String product = connection.getMetaData().getDatabaseProductName();
                boolean memory = "H2".equalsIgnoreCase(product) && connection.getMetaData().getURL().contains(":mem:");
                return Map.of("connection", "UP", "storage", memory ? "H2_MEMORY" : product,
                        "persistent", !memory && ("MySQL".equalsIgnoreCase(product) || "MariaDB".equalsIgnoreCase(product)));
            });
            return ResponseEntity.ok(ApiResponse.ok(Map.of("status", "UP", "time", Instant.now().toString(), "database", database)));
        } catch (DataAccessException exception) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new ApiResponse<>(false, null, "数据库暂时不可用，请稍后重试。"));
        }
    }
}

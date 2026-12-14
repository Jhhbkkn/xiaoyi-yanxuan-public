package com.xiaoyi.yanxuan.university;

import com.xiaoyi.yanxuan.common.BusinessException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/universities/reference-archive")
public class SchoolReferenceArchiveController {
    private final JdbcTemplate jdbc;

    public SchoolReferenceArchiveController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/学校总览.html")
    public ResponseEntity<String> index() {
        return document("学校总览.html", MediaType.TEXT_HTML);
    }

    @GetMapping("/各校/{school}/浏览.html")
    public ResponseEntity<String> school(@PathVariable String school) {
        return document("各校/" + school + "/浏览.html", MediaType.TEXT_HTML);
    }

    @GetMapping("/各校/{school}/资料.json")
    public ResponseEntity<String> data(@PathVariable String school) {
        return document("各校/" + school + "/资料.json", MediaType.APPLICATION_JSON);
    }

    private ResponseEntity<String> document(String path, MediaType mediaType) {
        var rows = jdbc.queryForList(
                "SELECT content FROM school_reference_archive WHERE document_path=?",
                String.class, path);
        if (rows.isEmpty()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "未找到新版院校资料");
        }
        return ResponseEntity.ok()
                .contentType(new MediaType(mediaType, StandardCharsets.UTF_8))
                .header("Content-Security-Policy",
                        "sandbox allow-scripts; default-src 'none'; style-src 'unsafe-inline'; "
                        + "script-src 'unsafe-inline'; base-uri 'none'; form-action 'none'")
                .header("Cache-Control", "no-cache")
                .body(rows.get(0));
    }
}

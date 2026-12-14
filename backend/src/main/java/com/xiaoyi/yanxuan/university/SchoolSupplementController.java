package com.xiaoyi.yanxuan.university;

import com.xiaoyi.yanxuan.common.ApiResponse;
import org.springframework.web.bind.annotation.*;

@RestController
public class SchoolSupplementController {
    private final SchoolSupplementService service;
    public SchoolSupplementController(SchoolSupplementService service) { this.service = service; }
    @GetMapping("/api/universities/source-records/{name}/supplement")
    public ApiResponse<SchoolSupplementService.Supplement> read(@PathVariable String name, @RequestParam(required = false) String recordId) {
        return ApiResponse.ok(service.read(name, recordId));
    }
}

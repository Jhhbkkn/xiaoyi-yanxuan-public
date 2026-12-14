package com.xiaoyi.yanxuan.admin;

import com.xiaoyi.yanxuan.admin.dto.UniversityWriteRequest;
import com.xiaoyi.yanxuan.common.ApiResponse;
import com.xiaoyi.yanxuan.university.entity.University;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Legacy V1 endpoint disabled by default; current operations use /api/admin/operations. */
@RestController
@ConditionalOnProperty(name = "app.legacy-v1-api.enabled", havingValue = "true")
@RequestMapping("/api/admin/universities")
public class AdminUniversityController {
    private final AdminUniversityService service;

    public AdminUniversityController(AdminUniversityService service) {
        this.service = service;
    }

    @PostMapping
    public ApiResponse<University> create(@Valid @RequestBody UniversityWriteRequest request) {
        return ApiResponse.ok(service.create(request));
    }

    @PutMapping("/{id}")
    public ApiResponse<University> update(@PathVariable Long id, @Valid @RequestBody UniversityWriteRequest request) {
        return ApiResponse.ok(service.update(id, request));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ApiResponse.ok("院校已删除");
    }
}

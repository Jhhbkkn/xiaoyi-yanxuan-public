package com.xiaoyi.yanxuan.university;

import com.xiaoyi.yanxuan.common.ApiResponse;
import com.xiaoyi.yanxuan.common.PageResponse;
import com.xiaoyi.yanxuan.university.dto.UniversityDetailResponse;
import com.xiaoyi.yanxuan.university.dto.AnnualRecordResponse;
import com.xiaoyi.yanxuan.university.entity.University;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Legacy V1 endpoint disabled by default; physical tables remain untouched. */
@RestController
@ConditionalOnProperty(name = "app.legacy-v1-api.enabled", havingValue = "true")
@RequestMapping("/api/universities")
public class UniversityController {
    private final UniversityService universityService;

    public UniversityController(UniversityService universityService) {
        this.universityService = universityService;
    }

    @GetMapping
    public ApiResponse<PageResponse<University>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String province,
            @RequestParam(required = false) String dataStatus) {
        return ApiResponse.ok(universityService.list(page, size, keyword, province, dataStatus));
    }

    @GetMapping("/{id}")
    public ApiResponse<UniversityDetailResponse> detail(@PathVariable Long id) {
        return ApiResponse.ok(universityService.detail(id));
    }

    @GetMapping("/{id}/annual-records")
    public ApiResponse<PageResponse<AnnualRecordResponse>> annualRecords(@PathVariable Long id,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(universityService.annualRecords(id, page, size));
    }
}

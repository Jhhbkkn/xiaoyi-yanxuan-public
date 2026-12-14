package com.xiaoyi.yanxuan.admission;

import com.xiaoyi.yanxuan.admission.dto.OfferingDetailResponse;
import com.xiaoyi.yanxuan.admission.entity.AdmissionOffering;
import com.xiaoyi.yanxuan.common.ApiResponse;
import com.xiaoyi.yanxuan.common.PageResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Legacy V1 endpoint disabled by default; physical tables remain untouched. */
@RestController
@ConditionalOnProperty(name = "app.legacy-v1-api.enabled", havingValue = "true")
@RequestMapping("/api/admission-offerings")
public class AdmissionController {
    private final AdmissionService admissionService;

    public AdmissionController(AdmissionService admissionService) {
        this.admissionService = admissionService;
    }

    @GetMapping
    public ApiResponse<PageResponse<AdmissionOffering>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Long universityId,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) String majorCode,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String degreeType,
            @RequestParam(required = false) String studyMode) {
        return ApiResponse.ok(admissionService.list(page, size, universityId, year, majorCode, keyword, degreeType, studyMode));
    }

    @GetMapping("/{id}")
    public ApiResponse<OfferingDetailResponse> detail(@PathVariable Long id) {
        return ApiResponse.ok(admissionService.detail(id));
    }
}

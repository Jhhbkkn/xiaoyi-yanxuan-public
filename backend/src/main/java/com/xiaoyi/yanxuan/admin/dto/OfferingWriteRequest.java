package com.xiaoyi.yanxuan.admin.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record OfferingWriteRequest(
        @NotBlank(message = "记录编号不能为空") @Size(max = 32) String recordKey,
        @NotNull(message = "院校ID不能为空") Long universityId,
        Long collegeId,
        @NotNull(message = "年份不能为空") @Min(2000) @Max(2100) Integer year,
        @Size(max = 32) String majorCode,
        @NotBlank(message = "专业名称不能为空") @Size(max = 200) String majorName,
        String codeLevel,
        String degreeType,
        String studyMode,
        String campus,
        String directionName,
        String admissionMethod,
        String specialType,
        Integer totalPlan,
        Integer recommendedPlan,
        Integer unifiedPlanOrDifference,
        String planBasis,
        String subjectScopeStatus,
        String verificationStatus,
        String sourceKey,
        String sourceUrl,
        String notes) {
}

package com.xiaoyi.yanxuan.admission.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("admission_offering")
public class AdmissionOffering {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String recordKey;
    private Long universityId;
    private Long collegeId;
    private Integer admissionYear;
    private String majorCode;
    private String majorName;
    private String codeLevel;
    private String degreeType;
    private String studyMode;
    private String campus;
    private String directionName;
    private String admissionMethod;
    private String specialType;
    private Integer totalPlan;
    private Integer recommendedPlan;
    private Integer unifiedPlanOrDifference;
    private String planBasis;
    private String subjectScopeStatus;
    private String verificationStatus;
    private String sourceKey;
    private String sourceUrl;
    private String notes;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}

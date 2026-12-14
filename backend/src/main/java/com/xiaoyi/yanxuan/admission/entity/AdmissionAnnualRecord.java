package com.xiaoyi.yanxuan.admission.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("admission_annual_record")
public class AdmissionAnnualRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String recordKey;
    private Long universityId;
    private String collegeName;
    private Integer admissionYear;
    private String majorCode;
    private String majorName;
    private String scopeLevel;
    private BigDecimal totalCutoff;
    private BigDecimal politicsCutoff;
    private BigDecimal englishCutoff;
    private BigDecimal businessOneCutoff;
    private BigDecimal businessTwoCutoff;
    private Integer retestEntrants;
    private BigDecimal retestMean;
    private Integer admitCount;
    private BigDecimal admitMean;
    private BigDecimal admitMin;
    private BigDecimal admitMax;
    private Integer planCount;
    private Integer specialCount;
    private BigDecimal retestAdmitRatio;
    private String entryScoresJson;
    private String sourceKey;
    private String sourceUrl;
    private String notes;
    private LocalDateTime createdAt;
}

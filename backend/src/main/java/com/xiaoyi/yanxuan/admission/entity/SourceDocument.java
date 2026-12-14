package com.xiaoyi.yanxuan.admission.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("source_document")
public class SourceDocument {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String sourceKey;
    private Long universityId;
    private String publisher;
    private String publishYear;
    private String sourceType;
    private String title;
    private String url;
    private String accessStatus;
    private String verificationStatus;
    private String notes;
    private LocalDate checkedAt;
    private LocalDateTime createdAt;
}

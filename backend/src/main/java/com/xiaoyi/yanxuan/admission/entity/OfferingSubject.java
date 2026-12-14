package com.xiaoyi.yanxuan.admission.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("offering_subject")
public class OfferingSubject {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long offeringId;
    private Integer subjectOrder;
    private String subjectCode;
    private String subjectName;
    private String applicability;
}

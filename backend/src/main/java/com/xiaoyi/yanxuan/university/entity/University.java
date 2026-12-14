package com.xiaoyi.yanxuan.university.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("university")
public class University {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String code;
    private String name;
    private String aliases;
    private String province;
    private String city;
    private String officialSite;
    private String graduateAdmissionsSite;
    @TableField("is_985")
    private Boolean is985;
    private String dataStatus;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}

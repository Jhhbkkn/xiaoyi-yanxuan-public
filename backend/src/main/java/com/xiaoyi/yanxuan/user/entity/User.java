package com.xiaoyi.yanxuan.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("app_user")
public class User {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String username;
    private String email;
    private String phone;
    private String passwordHash;
    private String displayName;
    private Boolean enabled;
    private Boolean emailVerified;
    private Integer authVersion;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}

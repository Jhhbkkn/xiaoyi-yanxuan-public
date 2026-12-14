package com.xiaoyi.yanxuan.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "手机号或邮箱不能为空") @Size(max = 120, message = "账号长度不能超过120位") String identity,
        @NotBlank(message = "密码不能为空") @Size(max = 72, message = "密码长度不能超过72位") String password) {}

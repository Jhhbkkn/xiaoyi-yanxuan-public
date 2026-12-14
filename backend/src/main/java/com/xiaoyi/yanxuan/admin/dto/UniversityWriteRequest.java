package com.xiaoyi.yanxuan.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UniversityWriteRequest(
        @NotBlank(message = "院校代码不能为空") @Size(max = 32) String code,
        @NotBlank(message = "院校名称不能为空") @Size(max = 100) String name,
        @Size(max = 255) String aliases,
        @NotBlank(message = "省份不能为空") @Size(max = 50) String province,
        @NotBlank(message = "城市不能为空") @Size(max = 50) String city,
        @Size(max = 500) String officialSite,
        @Size(max = 500) String graduateAdmissionsSite,
        @NotBlank(message = "数据状态不能为空") String dataStatus) {
}

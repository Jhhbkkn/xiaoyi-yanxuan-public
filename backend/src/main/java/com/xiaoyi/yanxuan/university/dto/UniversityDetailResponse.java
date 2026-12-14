package com.xiaoyi.yanxuan.university.dto;

import com.xiaoyi.yanxuan.university.entity.University;

public record UniversityDetailResponse(University university, long offeringCount, long annualRecordCount) {
}

package com.xiaoyi.yanxuan.admission.dto;

import com.xiaoyi.yanxuan.admission.entity.AdmissionAnnualRecord;
import com.xiaoyi.yanxuan.admission.entity.AdmissionOffering;
import com.xiaoyi.yanxuan.admission.entity.OfferingSubject;
import java.util.List;

public record OfferingDetailResponse(
        AdmissionOffering offering,
        List<OfferingSubject> subjects,
        List<AdmissionAnnualRecord> history) {
}

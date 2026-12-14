package com.xiaoyi.yanxuan.university.dto;

import com.xiaoyi.yanxuan.admission.entity.AdmissionAnnualRecord;
import com.xiaoyi.yanxuan.admission.entity.SourceDocument;
import java.util.List;

public record AnnualRecordResponse(AdmissionAnnualRecord record, List<SourceDocument> sources) {}

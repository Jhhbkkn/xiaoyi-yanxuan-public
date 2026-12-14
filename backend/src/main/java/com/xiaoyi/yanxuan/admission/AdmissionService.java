package com.xiaoyi.yanxuan.admission;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xiaoyi.yanxuan.admission.dto.OfferingDetailResponse;
import com.xiaoyi.yanxuan.admission.entity.AdmissionAnnualRecord;
import com.xiaoyi.yanxuan.admission.entity.AdmissionOffering;
import com.xiaoyi.yanxuan.admission.entity.OfferingSubject;
import com.xiaoyi.yanxuan.admission.mapper.AdmissionAnnualRecordMapper;
import com.xiaoyi.yanxuan.admission.mapper.AdmissionOfferingMapper;
import com.xiaoyi.yanxuan.admission.mapper.OfferingSubjectMapper;
import com.xiaoyi.yanxuan.common.BusinessException;
import com.xiaoyi.yanxuan.common.PageResponse;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class AdmissionService {
    private final AdmissionOfferingMapper offeringMapper;
    private final OfferingSubjectMapper subjectMapper;
    private final AdmissionAnnualRecordMapper annualRecordMapper;

    public AdmissionService(AdmissionOfferingMapper offeringMapper, OfferingSubjectMapper subjectMapper,
                            AdmissionAnnualRecordMapper annualRecordMapper) {
        this.offeringMapper = offeringMapper;
        this.subjectMapper = subjectMapper;
        this.annualRecordMapper = annualRecordMapper;
    }

    public PageResponse<AdmissionOffering> list(int page, int size, Long universityId, Integer year,
                                                 String majorCode, String keyword, String degreeType,
                                                 String studyMode) {
        LambdaQueryWrapper<AdmissionOffering> query = new LambdaQueryWrapper<AdmissionOffering>()
                .eq(universityId != null, AdmissionOffering::getUniversityId, universityId)
                .eq(year != null, AdmissionOffering::getAdmissionYear, year)
                .eq(StringUtils.hasText(majorCode), AdmissionOffering::getMajorCode, majorCode)
                .eq(StringUtils.hasText(degreeType), AdmissionOffering::getDegreeType, degreeType)
                .eq(StringUtils.hasText(studyMode), AdmissionOffering::getStudyMode, studyMode)
                .and(StringUtils.hasText(keyword), wrapper -> wrapper
                        .like(AdmissionOffering::getMajorName, keyword)
                        .or().like(AdmissionOffering::getDirectionName, keyword))
                .orderByDesc(AdmissionOffering::getAdmissionYear)
                .orderByAsc(AdmissionOffering::getUniversityId, AdmissionOffering::getMajorCode);
        return PageResponse.from(offeringMapper.selectPage(Page.of(Math.max(page, 1), Math.min(Math.max(size, 1), 100)), query));
    }

    public OfferingDetailResponse detail(Long id) {
        AdmissionOffering offering = require(id);
        List<OfferingSubject> subjects = subjectMapper.selectList(new LambdaQueryWrapper<OfferingSubject>()
                .eq(OfferingSubject::getOfferingId, id)
                .orderByAsc(OfferingSubject::getSubjectOrder));
        LambdaQueryWrapper<AdmissionAnnualRecord> historyQuery = new LambdaQueryWrapper<AdmissionAnnualRecord>()
                .eq(AdmissionAnnualRecord::getUniversityId, offering.getUniversityId());
        if (StringUtils.hasText(offering.getMajorCode())) {
            historyQuery.eq(AdmissionAnnualRecord::getMajorCode, offering.getMajorCode());
        } else {
            historyQuery.like(AdmissionAnnualRecord::getMajorName, offering.getMajorName());
        }
        List<AdmissionAnnualRecord> history = annualRecordMapper.selectList(historyQuery.orderByDesc(AdmissionAnnualRecord::getAdmissionYear));
        return new OfferingDetailResponse(offering, subjects, history);
    }

    public AdmissionOffering require(Long id) {
        AdmissionOffering offering = offeringMapper.selectById(id);
        if (offering == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "招生方向不存在");
        }
        return offering;
    }
}

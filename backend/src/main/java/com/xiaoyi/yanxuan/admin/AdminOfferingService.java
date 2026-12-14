package com.xiaoyi.yanxuan.admin;

import com.xiaoyi.yanxuan.admin.dto.OfferingWriteRequest;
import com.xiaoyi.yanxuan.admission.AdmissionService;
import com.xiaoyi.yanxuan.admission.entity.AdmissionOffering;
import com.xiaoyi.yanxuan.admission.mapper.AdmissionOfferingMapper;
import com.xiaoyi.yanxuan.university.UniversityService;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;

@Service
public class AdminOfferingService {
    private final AdmissionOfferingMapper offeringMapper;
    private final AdmissionService admissionService;
    private final UniversityService universityService;

    public AdminOfferingService(AdmissionOfferingMapper offeringMapper, AdmissionService admissionService,
                                UniversityService universityService) {
        this.offeringMapper = offeringMapper;
        this.admissionService = admissionService;
        this.universityService = universityService;
    }

    public AdmissionOffering create(OfferingWriteRequest request) {
        universityService.require(request.universityId());
        AdmissionOffering offering = new AdmissionOffering();
        apply(offering, request);
        offering.setCreatedAt(LocalDateTime.now());
        offering.setUpdatedAt(LocalDateTime.now());
        offeringMapper.insert(offering);
        return offering;
    }

    public AdmissionOffering update(Long id, OfferingWriteRequest request) {
        universityService.require(request.universityId());
        AdmissionOffering offering = admissionService.require(id);
        apply(offering, request);
        offering.setUpdatedAt(LocalDateTime.now());
        offeringMapper.updateById(offering);
        return offering;
    }

    public void delete(Long id) {
        admissionService.require(id);
        offeringMapper.deleteById(id);
    }

    private void apply(AdmissionOffering target, OfferingWriteRequest source) {
        target.setRecordKey(source.recordKey());
        target.setUniversityId(source.universityId());
        target.setCollegeId(source.collegeId());
        target.setAdmissionYear(source.year());
        target.setMajorCode(source.majorCode());
        target.setMajorName(source.majorName());
        target.setCodeLevel(source.codeLevel());
        target.setDegreeType(source.degreeType());
        target.setStudyMode(source.studyMode());
        target.setCampus(source.campus());
        target.setDirectionName(source.directionName());
        target.setAdmissionMethod(source.admissionMethod());
        target.setSpecialType(source.specialType());
        target.setTotalPlan(source.totalPlan());
        target.setRecommendedPlan(source.recommendedPlan());
        target.setUnifiedPlanOrDifference(source.unifiedPlanOrDifference());
        target.setPlanBasis(source.planBasis());
        target.setSubjectScopeStatus(source.subjectScopeStatus() == null ? "UNKNOWN" : source.subjectScopeStatus());
        target.setVerificationStatus(source.verificationStatus() == null ? "VERIFIED" : source.verificationStatus());
        target.setSourceKey(source.sourceKey());
        target.setSourceUrl(source.sourceUrl());
        target.setNotes(source.notes());
    }
}

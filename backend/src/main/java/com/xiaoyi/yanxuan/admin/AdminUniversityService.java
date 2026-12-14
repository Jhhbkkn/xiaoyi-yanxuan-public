package com.xiaoyi.yanxuan.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xiaoyi.yanxuan.admin.dto.UniversityWriteRequest;
import com.xiaoyi.yanxuan.admission.entity.AdmissionAnnualRecord;
import com.xiaoyi.yanxuan.admission.entity.AdmissionOffering;
import com.xiaoyi.yanxuan.admission.mapper.AdmissionAnnualRecordMapper;
import com.xiaoyi.yanxuan.admission.mapper.AdmissionOfferingMapper;
import com.xiaoyi.yanxuan.common.BusinessException;
import com.xiaoyi.yanxuan.university.UniversityService;
import com.xiaoyi.yanxuan.university.entity.University;
import com.xiaoyi.yanxuan.university.mapper.UniversityMapper;
import java.time.LocalDateTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class AdminUniversityService {
    private final UniversityMapper universityMapper;
    private final UniversityService universityService;
    private final AdmissionOfferingMapper offeringMapper;
    private final AdmissionAnnualRecordMapper annualRecordMapper;

    public AdminUniversityService(UniversityMapper universityMapper, UniversityService universityService,
                                  AdmissionOfferingMapper offeringMapper, AdmissionAnnualRecordMapper annualRecordMapper) {
        this.universityMapper = universityMapper;
        this.universityService = universityService;
        this.offeringMapper = offeringMapper;
        this.annualRecordMapper = annualRecordMapper;
    }

    public University create(UniversityWriteRequest request) {
        University university = new University();
        apply(university, request);
        university.setIs985(true);
        university.setCreatedAt(LocalDateTime.now());
        university.setUpdatedAt(LocalDateTime.now());
        universityMapper.insert(university);
        return university;
    }

    public University update(Long id, UniversityWriteRequest request) {
        University university = universityService.require(id);
        apply(university, request);
        university.setUpdatedAt(LocalDateTime.now());
        universityMapper.updateById(university);
        return university;
    }

    public void delete(Long id) {
        universityService.require(id);
        long linked = offeringMapper.selectCount(new LambdaQueryWrapper<AdmissionOffering>().eq(AdmissionOffering::getUniversityId, id))
                + annualRecordMapper.selectCount(new LambdaQueryWrapper<AdmissionAnnualRecord>().eq(AdmissionAnnualRecord::getUniversityId, id));
        if (linked > 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "该院校已有招生数据，不能直接删除");
        }
        universityMapper.deleteById(id);
    }

    private void apply(University target, UniversityWriteRequest source) {
        target.setCode(source.code());
        target.setName(source.name());
        target.setAliases(source.aliases());
        target.setProvince(source.province());
        target.setCity(source.city());
        target.setOfficialSite(source.officialSite());
        target.setGraduateAdmissionsSite(source.graduateAdmissionsSite());
        target.setDataStatus(source.dataStatus());
    }
}

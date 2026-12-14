package com.xiaoyi.yanxuan.university;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xiaoyi.yanxuan.admission.entity.AdmissionAnnualRecord;
import com.xiaoyi.yanxuan.admission.entity.AdmissionOffering;
import com.xiaoyi.yanxuan.admission.mapper.AdmissionAnnualRecordMapper;
import com.xiaoyi.yanxuan.admission.mapper.AdmissionOfferingMapper;
import com.xiaoyi.yanxuan.admission.entity.SourceDocument;
import com.xiaoyi.yanxuan.admission.mapper.SourceDocumentMapper;
import com.xiaoyi.yanxuan.university.dto.AnnualRecordResponse;
import java.util.Arrays;
import java.util.List;
import com.xiaoyi.yanxuan.common.BusinessException;
import com.xiaoyi.yanxuan.common.PageResponse;
import com.xiaoyi.yanxuan.university.dto.UniversityDetailResponse;
import com.xiaoyi.yanxuan.university.entity.University;
import com.xiaoyi.yanxuan.university.mapper.UniversityMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class UniversityService {
    private final UniversityMapper universityMapper;
    private final AdmissionOfferingMapper offeringMapper;
    private final AdmissionAnnualRecordMapper annualRecordMapper;
    private final SourceDocumentMapper sourceMapper;

    public UniversityService(UniversityMapper universityMapper, AdmissionOfferingMapper offeringMapper,
                             AdmissionAnnualRecordMapper annualRecordMapper, SourceDocumentMapper sourceMapper) {
        this.universityMapper = universityMapper;
        this.offeringMapper = offeringMapper;
        this.annualRecordMapper = annualRecordMapper;
        this.sourceMapper = sourceMapper;
    }

    public PageResponse<AnnualRecordResponse> annualRecords(Long id, int page, int size) {
        require(id);
        var records = annualRecordMapper.selectPage(Page.of(normalizePage(page), normalizeSize(size)),
                new LambdaQueryWrapper<AdmissionAnnualRecord>().eq(AdmissionAnnualRecord::getUniversityId, id)
                        .orderByDesc(AdmissionAnnualRecord::getAdmissionYear).orderByAsc(AdmissionAnnualRecord::getId));
        var keys = records.getRecords().stream().filter(record -> record.getSourceKey() != null)
                .flatMap(record -> Arrays.stream(record.getSourceKey().split(";"))).distinct().toList();
        List<SourceDocument> sources = keys.isEmpty() ? List.of() : sourceMapper.selectList(
                new LambdaQueryWrapper<SourceDocument>().in(SourceDocument::getSourceKey, keys));
        var items = records.getRecords().stream().map(record -> new AnnualRecordResponse(record,
                sources.stream().filter(source -> Arrays.asList(record.getSourceKey() == null ? new String[0] : record.getSourceKey().split(";"))
                        .contains(source.getSourceKey())).toList())).toList();
        return new PageResponse<>(items, records.getTotal(), records.getCurrent(), records.getSize(), records.getPages());
    }

    public PageResponse<University> list(int page, int size, String keyword, String province, String dataStatus) {
        LambdaQueryWrapper<University> query = new LambdaQueryWrapper<University>()
                .eq(StringUtils.hasText(province), University::getProvince, province)
                .eq(StringUtils.hasText(dataStatus), University::getDataStatus, dataStatus)
                .and(StringUtils.hasText(keyword), wrapper -> wrapper
                        .like(University::getName, keyword)
                        .or().like(University::getAliases, keyword)
                        .or().like(University::getCity, keyword))
                .orderByAsc(University::getId);
        return PageResponse.from(universityMapper.selectPage(Page.of(normalizePage(page), normalizeSize(size)), query));
    }

    public UniversityDetailResponse detail(Long id) {
        University university = require(id);
        long offerings = offeringMapper.selectCount(new LambdaQueryWrapper<AdmissionOffering>()
                .eq(AdmissionOffering::getUniversityId, id));
        long annual = annualRecordMapper.selectCount(new LambdaQueryWrapper<AdmissionAnnualRecord>()
                .eq(AdmissionAnnualRecord::getUniversityId, id));
        return new UniversityDetailResponse(university, offerings, annual);
    }

    public University require(Long id) {
        University university = universityMapper.selectById(id);
        if (university == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "院校不存在");
        }
        return university;
    }

    private int normalizePage(int page) {
        return Math.max(page, 1);
    }

    private int normalizeSize(int size) {
        return Math.min(Math.max(size, 1), 100);
    }
}

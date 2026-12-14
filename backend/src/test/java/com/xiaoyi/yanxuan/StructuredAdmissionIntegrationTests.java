package com.xiaoyi.yanxuan;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xiaoyi.yanxuan.operations.OperationAudit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class StructuredAdmissionIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @BeforeEach void seed() {
        jdbc.update("INSERT INTO source_school_record(school_name,original_json) VALUES ('结构化测试','{}'),('隔离学校','{}')");
        jdbc.update("INSERT INTO source_college_record(school_name,college_name) VALUES ('结构化测试','计算机学院')");
        jdbc.update("INSERT INTO source_major_record(record_key,school_name,college_name,major_name) VALUES ('STRUCT-A','结构化测试','计算机学院','计算机技术'),('STRUCT-B','结构化测试','计算机学院','人工智能')");
        jdbc.update("INSERT INTO structured_admission_school(school_name,format_version,snapshot_sha256,archive_sha256,legacy_sha256,override_count,override_revision,payload_sha256,annual_count,transfer_count) VALUES ('结构化测试',1,?,'','',0,0,?,1,3)",OperationAudit.hash("{}"),"a".repeat(64));
        String annual="{\"recordId\":\"STRUCT-A\",\"year\":2025,\"direction\":\"\",\"admittedMean\":1,\"source\":{\"title\":\"截图补充\"},\"structuredProvenance\":{\"kind\":\"SNAPSHOT\"}}";
        jdbc.update("INSERT INTO structured_admission_annual(school_name,record_key,admission_year,direction_key,row_position,admitted_mean,admitted_raw,first_choice_count,transfer_count,total_count,first_choice_raw,transfer_raw,total_raw,detail_json,detail_sha256) VALUES ('结构化测试','STRUCT-A',2025,'',0,293.4,'5',5,24,29,'5','24','29',?,?)",annual,OperationAudit.hash(annual));
        transfer("bound-a","STRUCT-A","BOUND",0);
        transfer("bound-b","STRUCT-B","BOUND",1);
        transfer("unbound",null,"SOURCE_SCOPE",2);
    }
    private void transfer(String key,String record,String binding,int index) {
        String detail="{\"id\":\""+key+"\",\"year\":2026,\"admittedMean\":1,\"raw\":\"原始调剂段\"}";
        jdbc.update("INSERT INTO structured_admission_transfer(school_name,transfer_key,record_key,admission_year,row_position,admitted_raw,admitted_count,quota_count,quota_raw,admitted_mean,binding_status,detail_json,detail_sha256) VALUES ('结构化测试',?,?,2026,?,'24',24,2,'2',299,?,?,?)",OperationAudit.hash(key),record,index,binding,detail,OperationAudit.hash(detail));
    }
    @Test void persistedTypedColumnsSupplyAnnualAndTransferApi() throws Exception {
        mvc.perform(get("/api/universities/source-records/结构化测试/supplement"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.structured",is(true)))
            .andExpect(jsonPath("$.data.formatVersion",is(1)))
            .andExpect(jsonPath("$.data.annual[0].admittedMean",is(293.4)))
            .andExpect(jsonPath("$.data.annual[0].admissionBreakdown.totalRaw",is("29")))
            .andExpect(jsonPath("$.data.annual[0].structuredProvenance.kind",is("SNAPSHOT")))
            .andExpect(jsonPath("$.data.transfers[0].admittedMean",is(299.0)))
            .andExpect(jsonPath("$.data.transfers[2].displayOnly",is(true)))
            .andExpect(jsonPath("$.data.transfers[2].recordId").isEmpty());
    }
    @Test void professionalAndSchoolIsolationRemainInForce() throws Exception {
        mvc.perform(get("/api/universities/source-records/结构化测试/supplement").param("recordId","STRUCT-A"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.transfers.length()",is(2)))
            .andExpect(jsonPath("$.data.transfers[0].id",is("bound-a")))
            .andExpect(jsonPath("$.data.transfers[1].id",is("unbound")));
        mvc.perform(get("/api/universities/source-records/隔离学校/supplement"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.structured",is(false)))
            .andExpect(jsonPath("$.data.annual.length()",is(0)));
        mvc.perform(get("/api/universities/source-records/隔离学校/supplement").param("recordId","STRUCT-A"))
            .andExpect(status().isNotFound());
    }
    @Test void changedSourceInvalidatesImportedProjection() throws Exception {
        jdbc.update("UPDATE source_school_record SET original_json='\"updated\"' WHERE school_name='结构化测试'");
        mvc.perform(get("/api/universities/source-records/结构化测试/supplement")).andExpect(status().isConflict());
    }
}

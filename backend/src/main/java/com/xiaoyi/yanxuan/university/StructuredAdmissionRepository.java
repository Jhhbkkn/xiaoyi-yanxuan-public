package com.xiaoyi.yanxuan.university;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.xiaoyi.yanxuan.common.BusinessException;
import com.xiaoyi.yanxuan.operations.OperationAudit;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Imported typed columns are authoritative; raw evidence remains independently traceable. */
@Repository
public class StructuredAdmissionRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    public StructuredAdmissionRepository(JdbcTemplate jdbc, ObjectMapper mapper) { this.jdbc=jdbc; this.mapper=mapper; }
    public record Stored(List<JsonNode> annual, List<JsonNode> transfers, int version) {}

    public Optional<Stored> read(String school, String recordId) {
        var meta=jdbc.queryForList("SELECT * FROM structured_admission_school WHERE school_name=?",school);
        if(meta.isEmpty()) return Optional.empty();
        var header=meta.get(0);
        var originals=jdbc.queryForList("SELECT original_json FROM source_school_record WHERE school_name=?",String.class,school);
        String snapshot=originals.isEmpty()?"":OperationAudit.hash(originals.get(0));
        var archives=jdbc.queryForList("SELECT content_sha256 FROM school_reference_archive WHERE document_path=?",String.class,"各校/"+school+"/资料.json");
        String archive=archives.isEmpty()?"":archives.get(0);
        var overrides=jdbc.queryForMap("SELECT COUNT(*) n,COALESCE(MAX(revision),0) revision FROM source_field_override WHERE school_name=?",school);
        String legacy="";
        if(archive.isEmpty()) {
            var rows=jdbc.queryForList("SELECT detail_json FROM source_annual_supplement WHERE school_name=? ORDER BY record_key,admission_year,direction_key",String.class,school);
            if(!rows.isEmpty()) legacy=OperationAudit.hash(String.join("\n",rows));
        }
        if(!snapshot.equals(header.get("snapshot_sha256")) || !archive.equals(header.get("archive_sha256"))
                || !legacy.equals(header.get("legacy_sha256"))
                || ((Number)overrides.get("n")).longValue()!=((Number)header.get("override_count")).longValue()
                || ((Number)overrides.get("revision")).longValue()!=((Number)header.get("override_revision")).longValue())
            throw new BusinessException(HttpStatus.CONFLICT,"院校来源已更新，结构化录取资料需要重新入库。");
        String filter=recordId==null?"":" AND record_key=?";
        Object[] args=recordId==null?new Object[]{school}:new Object[]{school,recordId};
        List<JsonNode> annual=jdbc.query("SELECT * FROM structured_admission_annual WHERE school_name=?"+filter+" ORDER BY admission_year DESC,row_position",
            (rs,index)->annual(rs),args);
        String transferFilter=recordId==null?"":" AND (record_key=? OR record_key IS NULL)";
        List<JsonNode> transfers=jdbc.query("SELECT * FROM structured_admission_transfer WHERE school_name=?"+transferFilter+" ORDER BY row_position",
            (rs,index)->transfer(rs),args);
        return Optional.of(new Stored(annual,transfers,((Number)header.get("format_version")).intValue()));
    }

    private ObjectNode annual(ResultSet rs) throws SQLException {
        ObjectNode row=json(rs.getString("detail_json"));
        row.put("recordId",rs.getString("record_key")); row.put("year",rs.getInt("admission_year")); row.put("direction",rs.getString("direction_key"));
        text(row,"collegeRaw",rs,"college_raw");text(row,"majorRaw",rs,"major_raw");text(row,"population",rs,"population_raw");
        number(row,"cutoff",rs,"cutoff");number(row,"admittedMin",rs,"admitted_min");number(row,"admittedMax",rs,"admitted_max");number(row,"admittedMean",rs,"admitted_mean");number(row,"entrantMean",rs,"entrant_mean");
        text(row,"entrantsRaw",rs,"entrants_raw");text(row,"admittedRaw",rs,"admitted_raw");text(row,"planRaw",rs,"plan_raw");text(row,"recommendedRaw",rs,"recommended_raw");text(row,"ratioRaw",rs,"ratio_raw");
        ObjectNode breakdown=row.path("admissionBreakdown") instanceof ObjectNode node?node:mapper.createObjectNode();
        text(breakdown,"firstChoiceRaw",rs,"first_choice_raw");text(breakdown,"transferRaw",rs,"transfer_raw");text(breakdown,"totalRaw",rs,"total_raw");
        row.set("admissionBreakdown",breakdown);
        return row;
    }
    private ObjectNode transfer(ResultSet rs) throws SQLException {
        ObjectNode row=json(rs.getString("detail_json"));
        text(row,"recordId",rs,"record_key");text(row,"collegeRaw",rs,"college_raw");text(row,"majorRaw",rs,"major_raw");
        if(rs.getObject("admission_year")==null)row.putNull("year");else row.put("year",rs.getInt("admission_year"));
        text(row,"admittedRaw",rs,"admitted_raw");text(row,"quotaRaw",rs,"quota_raw");text(row,"batchRaw",rs,"batch_raw");text(row,"transferState",rs,"transfer_state");text(row,"statusNote",rs,"status_note");
        number(row,"admittedMin",rs,"admitted_min");number(row,"admittedMax",rs,"admitted_max");number(row,"admittedMean",rs,"admitted_mean");
        row.put("bindingStatus",rs.getString("binding_status"));row.put("displayOnly","SOURCE_SCOPE".equals(rs.getString("binding_status")));
        return row;
    }
    private ObjectNode json(String value) {try{return (ObjectNode)mapper.readTree(value);}catch(Exception error){throw new IllegalStateException("结构化录取资料格式错误",error);}}
    private static void text(ObjectNode row,String key,ResultSet rs,String column)throws SQLException{String value=rs.getString(column);if(value==null)row.putNull(key);else row.put(key,value);}
    private static void number(ObjectNode row,String key,ResultSet rs,String column)throws SQLException{var value=rs.getBigDecimal(column);if(value==null)row.putNull(key);else row.put(key,value);}
}

package com.xiaoyi.yanxuan.university;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.xiaoyi.yanxuan.common.BusinessException;
import com.xiaoyi.yanxuan.operations.OperationAudit;
import jakarta.validation.constraints.*;
import java.net.URI;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Corrections are overlays. Original snapshots, shared scope and record identity are never replaced. */
@Service
public class SourceCorrectionService {
    private final JdbcTemplate jdbc; private final OperationAudit audit; private final ObjectMapper mapper;
    public SourceCorrectionService(JdbcTemplate jdbc,OperationAudit audit,ObjectMapper mapper){this.jdbc=jdbc;this.audit=audit;this.mapper=mapper;}
    public record Edit(@NotBlank @Size(max=100) String school,@NotBlank @Size(max=64) String recordId,
        @NotBlank @Size(max=100) String field,@NotNull @Size(max=4000) String raw,@NotBlank @Size(max=1000) String reason,
        @NotNull @Size(max=1200) String sourceUrl,@NotBlank @Size(max=64) String fingerprint,@Min(0) int revision,boolean restore){}
    public Map<String,Object> schools(String q,int page){
        String pattern="%"+q.trim().replace("!","!!").replace("%","!%").replace("_","!_")+"%";
        return Map.of("page",page,"total",jdbc.queryForObject("SELECT COUNT(*) FROM source_school_record WHERE school_name LIKE ? ESCAPE '!'",Long.class,pattern),
            "records",jdbc.queryForList("SELECT school_name,province,city,(SELECT COUNT(*) FROM source_major_record m WHERE m.school_name=s.school_name) majors FROM source_school_record s WHERE school_name LIKE ? ESCAPE '!' ORDER BY school_name LIMIT 20 OFFSET ?",pattern,(page-1)*20));
    }
    private List<Map<String,Object>> originals(String school,String record,String field){
        String filter=record==null?"":" AND m.record_key=? AND f.field_name=?";
        Object[] args=record==null?new Object[]{school}:new Object[]{school,record,field};
        return jdbc.queryForList("SELECT m.record_key,m.college_name,m.major_name,m.major_code,f.field_name,COALESCE(f.raw_value,s.raw_value) original_raw,f.status_text,f.detail_json,s.scope_description,sc.original_json FROM source_major_record m JOIN source_school_record sc ON sc.school_name=m.school_name JOIN source_major_field f ON f.record_key=m.record_key LEFT JOIN source_shared_record s ON s.school_name=f.shared_school AND s.shared_key=f.shared_key WHERE m.school_name=?"+filter+" ORDER BY m.record_key,f.field_name",args);
    }
    private String fingerprint(Map<String,Object> row){return OperationAudit.hash(audit.json(Arrays.asList(row.get("original_json"),row.get("original_raw"),row.get("status_text"),row.get("detail_json"),row.get("scope_description"))));}
    public Map<String,Object> fields(String school){
        var rows=originals(school,null,null);
        Map<String,Map<String,Object>> overrides=new LinkedHashMap<>();
        for(var o:jdbc.queryForList("SELECT * FROM source_field_override WHERE school_name=?",school))overrides.put(o.get("record_key")+"\u0000"+o.get("field_name"),o);
        for(var row:rows){String fp=fingerprint(row);row.remove("original_json");row.put("fingerprint",fp);
            var override=overrides.get(row.get("record_key")+"\u0000"+row.get("field_name"));
            row.put("override",override);row.put("revision",override==null?0:override.get("revision"));
            row.put("conflict",override!=null&&!fp.equals(override.get("original_fingerprint")));
        }
        return Map.of("school",school,"records",rows);
    }
    @Transactional
    public void edit(long actor,Edit edit){
        // Lock the parent to serialize first edits too, and to coordinate with source imports.
        var exists=jdbc.queryForList("SELECT school_name FROM source_school_record WHERE school_name=? FOR UPDATE",edit.school());
        if(exists.isEmpty())throw missing();
        var rows=originals(edit.school(),edit.recordId(),edit.field());if(rows.isEmpty())throw missing();
        String fp=fingerprint(rows.get(0));
        if(!fp.equals(edit.fingerprint()))throw conflict();
        var before=jdbc.queryForList("SELECT * FROM source_field_override WHERE school_name=? AND record_key=? AND field_name=? FOR UPDATE",edit.school(),edit.recordId(),edit.field());
        int revision=before.isEmpty()?0:((Number)before.get(0).get("revision")).intValue();
        if(revision!=edit.revision())throw conflict();
        if(!edit.restore()){
            try {URI uri=URI.create(edit.sourceUrl());if(!List.of("http","https").contains(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null)throw new IllegalArgumentException();}
            catch(Exception error){throw new BusinessException(HttpStatus.BAD_REQUEST,"请提供可核对的 HTTP 或 HTTPS 资料来源链接。");}
            if(edit.raw().isBlank())throw new BusinessException(HttpStatus.BAD_REQUEST,"请填写修正值，缺失资料可填写 /。");
        }
        // Revisions come from the append-only audit sequence, so restore/recreate cannot reuse a stale revision.
        int next=jdbc.queryForObject("SELECT COALESCE(MAX(id),0)+1 FROM operation_audit",Integer.class);
        jdbc.update("DELETE FROM source_field_override WHERE school_name=? AND record_key=? AND field_name=?",edit.school(),edit.recordId(),edit.field());
        if(!edit.restore())jdbc.update("INSERT INTO source_field_override(school_name,record_key,field_name,raw_value,reason,source_url,original_fingerprint,revision,actor_id) VALUES(?,?,?,?,?,?,?,?,?)",edit.school(),edit.recordId(),edit.field(),edit.raw().strip(),edit.reason().strip(),edit.sourceUrl(),fp,next,actor);
        audit.record(actor,edit.restore()?"SOURCE_RESTORE":"SOURCE_CORRECT",edit.school()+"/"+edit.recordId()+"/"+edit.field(),before,edit,edit.reason());
    }
    void apply(String school,Map<String,SourceSchoolRepository.Major> majors){
        String filter=school==null?"":" WHERE school_name=?";Object[] args=school==null?new Object[0]:new Object[]{school};
        var overrides=jdbc.queryForList("SELECT * FROM source_field_override"+filter+" ORDER BY school_name,record_key,field_name",args);
        for(var o:overrides){String id=(String)o.get("record_key"),label=(String)o.get("field_name"),name=(String)o.get("school_name");
            var major=majors.get(id);if(major==null||!major.fields().containsKey(label))continue;
            var originals=originals(name,id,label);if(originals.isEmpty()||!fingerprint(originals.get(0)).equals(o.get("original_fingerprint")))continue;
            var field=major.fields().get(label);ObjectNode detail=mapper.createObjectNode();
            detail.set("originalDetail",field.detail());detail.put("originalRaw",field.raw());detail.put("originalStatus",field.status());
            detail.set("adminCorrection",mapper.valueToTree(Map.of("reason",o.get("reason"),"sourceUrl",o.get("source_url"),"revision",o.get("revision"),"updatedAt",o.get("updated_at").toString(),"status","待核对")));
            major.fields().put(label,new SourceSchoolRepository.Field((String)o.get("raw_value"),field.shared(),"待核对（管理员修正）"+(field.status()==null?"":"；"+field.status()),detail));
        }
    }
    String effectiveHash(String school,String original){
        var effective=new ArrayList<Object>();
        for(var o:jdbc.queryForList("SELECT * FROM source_field_override WHERE school_name=? ORDER BY record_key,field_name",school)){
            var rows=originals(school,(String)o.get("record_key"),(String)o.get("field_name"));
            if(!rows.isEmpty()&&fingerprint(rows.get(0)).equals(o.get("original_fingerprint")))effective.add(Arrays.asList(o.get("record_key"),o.get("field_name"),o.get("raw_value"),o.get("revision"),o.get("source_url"),o.get("reason")));
        }
        return OperationAudit.hash(effective.isEmpty()?original:original+"\nCORRECTIONS:"+audit.json(effective));
    }
    private BusinessException conflict(){return new BusinessException(HttpStatus.CONFLICT,"资料或修正记录已变化，请刷新后重新核对。");}
    private BusinessException missing(){return new BusinessException(HttpStatus.NOT_FOUND,"院校或字段不存在，请刷新后重新选择。");}
}

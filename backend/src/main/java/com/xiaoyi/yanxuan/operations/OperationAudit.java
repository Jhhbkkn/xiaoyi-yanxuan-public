package com.xiaoyi.yanxuan.operations;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class OperationAudit {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    public OperationAudit(JdbcTemplate jdbc, ObjectMapper mapper) { this.jdbc=jdbc; this.mapper=mapper; }
    public void record(long actor, String action, String target, Object before, Object after, String reason) {
        jdbc.update("INSERT INTO operation_audit(actor_id,action_name,target_key,before_json,after_json,reason) VALUES(?,?,?,?,?,?)",
                actor,action,target,json(before),json(after),reason);
    }
    public String json(Object value) {
        try { return mapper.writeValueAsString(value); } catch(Exception error) { throw new IllegalStateException("操作记录保存失败"); }
    }
    public static String hash(String value) {
        try { return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8))); }
        catch(Exception error) { throw new IllegalStateException(error); }
    }
}

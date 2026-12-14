package com.xiaoyi.yanxuan.operations;

import com.xiaoyi.yanxuan.common.BusinessException;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OperationsService {
    private final JdbcTemplate jdbc; private final OperationAudit audit;
    public OperationsService(JdbcTemplate jdbc,OperationAudit audit) {this.jdbc=jdbc;this.audit=audit;}
    public Map<String,Object> overview() {
        Map<String,Object> out=new LinkedHashMap<>();
        out.put("users",count("app_user"));out.put("schools",count("source_school_record"));out.put("majors",count("source_major_record"));
        out.put("openFeedback",jdbc.queryForObject("SELECT COUNT(*) FROM user_feedback WHERE status_text<>'RESOLVED'",Long.class));
        out.put("corrections",count("source_field_override"));return out;
    }
    private long count(String table) {return jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Long.class);}
    public Map<String,Object> users(String query,int page) {
        String match="%"+query.trim().replace("!","!!").replace("%","!%").replace("_","!_")+"%";
        String where=" WHERE (username LIKE ? ESCAPE '!' OR COALESCE(email,'') LIKE ? ESCAPE '!')";
        return Map.of("total",jdbc.queryForObject("SELECT COUNT(*) FROM app_user"+where,Long.class,match,match),"page",page,
            "records",jdbc.queryForList("SELECT id,username,email,email_verified,display_name,enabled,created_at,EXISTS(SELECT 1 FROM user_role ur JOIN role r ON r.id=ur.role_id WHERE ur.user_id=app_user.id AND r.code='ADMIN') AS admin FROM app_user"+where+" ORDER BY id DESC LIMIT 20 OFFSET ?",match,match,(page-1)*20));
    }
    @Transactional
    public void enabled(long actor,long id,boolean value,String reason) {
        var rows=jdbc.queryForList("SELECT id,enabled FROM app_user WHERE id=? FOR UPDATE",id);if(rows.isEmpty())throw missing();
        if(actor==id||jdbc.queryForObject("SELECT COUNT(*) FROM user_role ur JOIN role r ON r.id=ur.role_id WHERE ur.user_id=? AND r.code='ADMIN'",Integer.class,id)>0)
            throw new BusinessException(HttpStatus.BAD_REQUEST,"管理员账号不能在此停用，请联系服务器维护者。");
        if(Objects.equals(rows.get(0).get("enabled"),value))return;
        jdbc.update("UPDATE app_user SET enabled=?,auth_version=auth_version+1,updated_at=CURRENT_TIMESTAMP WHERE id=?",value,id);
        jdbc.update("UPDATE account_email_code SET used_at=CURRENT_TIMESTAMP WHERE user_id=? AND used_at IS NULL",id);
        jdbc.update("UPDATE account_mail_token SET used_at=CURRENT_TIMESTAMP WHERE user_id=? AND used_at IS NULL",id);
        audit.record(actor,"USER_STATUS",Long.toString(id),rows.get(0),Map.of("enabled",value),reason);
    }
    @Transactional
    public void feedback(long user,String category,String content,String path) {
        if(!Set.of("DATA","BUG","SUGGESTION","OTHER").contains(category))throw new BusinessException(HttpStatus.BAD_REQUEST,"请选择有效的反馈类型");
        if(!path.isEmpty()&&(!path.startsWith("/")||path.startsWith("//")||path.contains("#")||path.contains("?")))throw new BusinessException(HttpStatus.BAD_REQUEST,"页面地址请填写站内路径，不包含查询参数。");
        jdbc.update("INSERT INTO user_feedback(user_id,category,content_text,page_path) VALUES(?,?,?,?)",user,category,content.strip(),path);
    }
    public Map<String,Object> feedbackList(Long user,String status,int page) {
        List<Object> args=new ArrayList<>();String filter=" WHERE 1=1";
        if(user!=null){filter+=" AND user_id=?";args.add(user);}
        if(!status.isBlank()){filter+=" AND status_text=?";args.add(status);}
        long total=jdbc.queryForObject("SELECT COUNT(*) FROM user_feedback"+filter,Long.class,args.toArray());
        args.add((page-1)*20);
        return Map.of("total",total,"page",page,"records",jdbc.queryForList("SELECT id,user_id,category,content_text,page_path,status_text,reply_text,created_at,updated_at FROM user_feedback"+filter+" ORDER BY id DESC LIMIT 20 OFFSET ?",args.toArray()));
    }
    @Transactional
    public void reply(long actor,long id,String status,String reply,String reason) {
        if(!Set.of("OPEN","IN_PROGRESS","RESOLVED").contains(status))throw new BusinessException(HttpStatus.BAD_REQUEST,"反馈状态无效");
        var before=jdbc.queryForList("SELECT status_text,reply_text FROM user_feedback WHERE id=? FOR UPDATE",id);if(before.isEmpty())throw missing();
        jdbc.update("UPDATE user_feedback SET status_text=?,reply_text=?,updated_at=CURRENT_TIMESTAMP WHERE id=?",status,reply.strip(),id);
        audit.record(actor,"FEEDBACK_REPLY",Long.toString(id),before.get(0),Map.of("status",status,"reply",reply),reason);
    }
    public Map<String,Object> audit(int page) {return Map.of("page",page,"total",count("operation_audit"),"records",jdbc.queryForList("SELECT id,actor_id,action_name,target_key,before_json,after_json,reason,created_at FROM operation_audit ORDER BY id DESC LIMIT 20 OFFSET ?",(page-1)*20));}
    private BusinessException missing(){return new BusinessException(HttpStatus.NOT_FOUND,"记录不存在，请刷新后重试。");}
}

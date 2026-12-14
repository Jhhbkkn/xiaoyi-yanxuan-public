package com.xiaoyi.yanxuan.operations;

import com.xiaoyi.yanxuan.assistant.AiProperties;
import com.xiaoyi.yanxuan.common.BusinessException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiOperations {
    private final JdbcTemplate jdbc; private final AiProperties properties; private final OperationAudit audit;
    public AiOperations(JdbcTemplate jdbc,AiProperties properties,OperationAudit audit) {this.jdbc=jdbc;this.properties=properties;this.audit=audit;}
    public record Control(boolean paused,int userDailyLimit,int dailyLimit,boolean configured,String model) {}
    public Control control() {return read(false);}
    private Control read(boolean lock) {
        return jdbc.queryForObject("SELECT paused,user_daily_limit,daily_limit FROM ai_runtime_control WHERE id=1"+(lock?" FOR UPDATE":""),
            (r,i)->new Control(r.getBoolean(1),r.getObject(2)==null?properties.getUserDailyLimit():r.getInt(2),r.getObject(3)==null?properties.getDailyLimit():r.getInt(3),properties.ready(),properties.getModel()));
    }
    public boolean paused() {return control().paused();}
    private LocalDate day() {return LocalDate.now(ZoneId.of("Asia/Shanghai"));}
    @Transactional
    public LocalDate reserve(long user) {
        LocalDate date=day();
        Control c=read(true);
        if(c.paused())throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,"AI 解读暂时维护中，仍可浏览院校资料。");
        int own=jdbc.queryForObject("SELECT COALESCE(SUM(attempts),0) FROM ai_usage_daily WHERE usage_day=? AND user_id=?",Integer.class,date,user);
        int total=jdbc.queryForObject("SELECT COALESCE(SUM(attempts),0) FROM ai_usage_daily WHERE usage_day=?",Integer.class,date);
        if(own>=c.userDailyLimit()||total>=c.dailyLimit())throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS,"今日 AI 调用次数已达上限，明天再继续；仍可查看原始院校资料。");
        if(jdbc.update("UPDATE ai_usage_daily SET attempts=attempts+1 WHERE usage_day=? AND user_id=?",date,user)==0)
            jdbc.update("INSERT INTO ai_usage_daily(usage_day,user_id,attempts) VALUES(?,?,1)",date,user);
        return date;
    }
    @Transactional
    public void finish(long user,LocalDate reservedDay,boolean success,int input,int output) {
        jdbc.update("UPDATE ai_usage_daily SET successes=successes+?,failures=failures+?,input_tokens=input_tokens+?,output_tokens=output_tokens+? WHERE usage_day=? AND user_id=?",
            success?1:0,success?0:1,Math.max(0,input),Math.max(0,output),reservedDay,user);
    }
    public LocalDate currentDay() {return day();}
    @Transactional
    public void update(long actor,boolean paused,int own,int total,String reason) {
        Control before=read(true);
        if(own<1||own>1000||total<1||total>10000)throw new BusinessException(HttpStatus.BAD_REQUEST,"每人每日请设置1–1000次，全站每日1–10000次。");
        jdbc.update("UPDATE ai_runtime_control SET paused=?,user_daily_limit=?,daily_limit=?,updated_at=CURRENT_TIMESTAMP WHERE id=1",paused,own,total);
        audit.record(actor,"AI_CONTROL","AI",before,control(),reason);
    }
    public Map<String,Object> usage(int days) {
        days=Math.max(1,Math.min(30,days));
        return Map.of("control",control(),"today",day(),"days",jdbc.queryForList("SELECT usage_day,SUM(attempts) attempts,SUM(successes) successes,SUM(failures) failures,SUM(input_tokens) input_tokens,SUM(output_tokens) output_tokens FROM ai_usage_daily WHERE usage_day>=? GROUP BY usage_day ORDER BY usage_day DESC",day().minusDays(days-1)),
            "note","次数为已发起调用；失败也可能计费。Token 仅含服务商成功返回的用量，不是费用账单。进行中的调用不受暂停影响。");
    }
}

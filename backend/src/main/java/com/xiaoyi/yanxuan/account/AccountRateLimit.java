package com.xiaoyi.yanxuan.account;

import com.xiaoyi.yanxuan.common.BusinessException;
import com.xiaoyi.yanxuan.operations.OperationAudit;
import java.sql.Timestamp;
import java.time.Instant;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountRateLimit {
    private final JdbcTemplate jdbc;
    public AccountRateLimit(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    @Transactional(propagation=Propagation.REQUIRES_NEW)
    public void cooldown(String namespace,String subject,int seconds) {
        String key=OperationAudit.hash("cooldown:"+namespace+":"+subject);
        Instant now=Instant.now();
        jdbc.update("INSERT INTO request_rate_bucket(bucket_key,hits,expires_at) VALUES(?,0,?) ON DUPLICATE KEY UPDATE bucket_key=bucket_key",key,Timestamp.from(now.minusSeconds(1)));
        Timestamp next=jdbc.queryForObject("SELECT expires_at FROM request_rate_bucket WHERE bucket_key=? FOR UPDATE",Timestamp.class,key);
        if(next.toInstant().isAfter(now))throw new BusinessException(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS,"请等待60秒后重新发送验证码。");
        jdbc.update("UPDATE request_rate_bucket SET hits=hits+1,expires_at=? WHERE bucket_key=?",Timestamp.from(now.plusSeconds(seconds)),key);
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW)
    public void consume(String namespace,String subject,int seconds,int max) {
        long period=Instant.now().getEpochSecond()/seconds;
        String key=OperationAudit.hash(namespace+":"+subject+":"+period);
        jdbc.update("INSERT INTO request_rate_bucket(bucket_key,hits,expires_at) VALUES(?,0,?) ON DUPLICATE KEY UPDATE bucket_key=bucket_key",key,Timestamp.from(Instant.ofEpochSecond((period+2)*seconds)));
        int hits=jdbc.queryForObject("SELECT hits FROM request_rate_bucket WHERE bucket_key=? FOR UPDATE",Integer.class,key);
        if(hits>=max)throw new BusinessException(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS,"操作过于频繁，请稍后重试。");
        jdbc.update("UPDATE request_rate_bucket SET hits=hits+1 WHERE bucket_key=?",key);
    }
}

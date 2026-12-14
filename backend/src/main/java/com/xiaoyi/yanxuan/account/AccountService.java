package com.xiaoyi.yanxuan.account;

import com.xiaoyi.yanxuan.common.BusinessException;
import com.xiaoyi.yanxuan.security.UserPrincipal;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AccountService {
    private static final Logger log = LoggerFactory.getLogger(AccountService.class);
    public static final int CODE_SECONDS=600, RESEND_SECONDS=60, MAX_ATTEMPTS=5;
    public static final String RESET_NOTICE="如果该邮箱对应可用账号，我们会发送六位验证码。请检查收件箱和垃圾邮件，验证码10分钟有效。";
    public record Dispatch(String notice,int expiresIn,int resendAfter) {}
    public record Status(String email,boolean emailVerified,boolean mailReady) {}
    private record PreparedSend(long userId, String purpose, String email, int authVersion,
                                String attemptId, String challenge, String code, String codeHash) {}
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final MailDelivery mail;
    private final AccountRateLimit limit;
    private final EmailCodeDigest digest;
    private final TransactionTemplate tx;
    private final SecureRandom random=new SecureRandom();

    public AccountService(JdbcTemplate jdbc,PasswordEncoder encoder,MailDelivery mail,AccountRateLimit limit,EmailCodeDigest digest,TransactionTemplate tx) {
        this.jdbc=jdbc;this.encoder=encoder;this.mail=mail;this.limit=limit;this.digest=digest;this.tx=tx;
    }
    public Status status(UserPrincipal user) {
        return jdbc.queryForObject("SELECT email,email_verified FROM app_user WHERE id=?",
                (rs,i)->new Status(rs.getString(1),rs.getBoolean(2),mail.ready()),user.id());
    }

    /**
     * Two-phase short transactions keep SMTP I/O outside DB connections and row locks.
     * Phase 1 records a persistent attempt_id without touching any existing valid code.
     * Phase 2 activates the new code only if the attempt is still latest and account state is unchanged.
     */
    public Dispatch requestReset(String value,String ip) {
        String email=email(value);
        sendLimit("reset",email,ip);
        requireMail();
        var receipt=new Dispatch(RESET_NOTICE,CODE_SECONDS,RESEND_SECONDS);
        PreparedSend prepared=tx.execute(status->prepareReset(email));
        if(prepared==null)return receipt;
        // Unknown/disabled accounts and delivery failures receive the same response. Never expose the code.
        try {
            mail.sendCode(email,"RESET",prepared.code());
        } catch(MailException error) {
            log.warn("Reset verification mail delivery failed: {}",error.getClass().getSimpleName());
            return receipt;
        }
        tx.executeWithoutResult(status->activateCode(prepared,false));
        return receipt;
    }

    public Dispatch requestVerification(UserPrincipal user,String value,String password,String ip) {
        String email=email(value);
        sendLimit("verify",Long.toString(user.id()),ip);
        requireMail();
        PreparedSend prepared=tx.execute(status->prepareVerification(user.id(),email,password));
        try {
            mail.sendCode(email,"VERIFY",prepared.code());
        } catch(MailException error) {
            log.warn("Bind verification mail delivery failed for userId={}: {}",user.id(),error.getClass().getSimpleName());
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,"验证码暂时发送失败，请稍后重试。");
        }
        tx.executeWithoutResult(status->activateCode(prepared,true));
        return new Dispatch("六位验证码已发送，请在10分钟内填写。验证成功前不会更换原邮箱。",CODE_SECONDS,RESEND_SECONDS);
    }

    private PreparedSend prepareReset(String email) {
        List<Long> ids=jdbc.queryForList("SELECT id FROM app_user WHERE email=? AND enabled=TRUE",Long.class,email);
        if(ids.isEmpty())return null;
        long id=ids.get(0);
        lock(id);
        var users=jdbc.queryForList("SELECT email,enabled,auth_version FROM app_user WHERE id=?",id);
        if(users.isEmpty()||!Boolean.TRUE.equals(users.get(0).get("enabled"))||!email.equals(users.get(0).get("email")))return null;
        int version=((Number)users.get(0).get("auth_version")).intValue();
        return prepareAttempt(id,email,"RESET",version);
    }

    private PreparedSend prepareVerification(long userId,String email,String password) {
        lock(userId);
        var row=jdbc.queryForMap("SELECT password_hash,email,email_verified,enabled,auth_version FROM app_user WHERE id=?",userId);
        if(!Boolean.TRUE.equals(row.get("enabled")))throw bad("当前账号不可用");
        if(password==null||!encoder.matches(password,(String)row.get("password_hash")))throw bad("当前密码不正确");
        if(jdbc.queryForObject("SELECT COUNT(*) FROM app_user WHERE email=? AND id<>?",Integer.class,email,userId)>0)
            throw bad("该邮箱暂不可绑定，请使用其他邮箱或找回对应账号");
        if(email.equals(row.get("email"))&&Boolean.TRUE.equals(row.get("email_verified")))throw bad("此邮箱已经验证");
        int version=((Number)row.get("auth_version")).intValue();
        return prepareAttempt(userId,email,"VERIFY",version);
    }

    private PreparedSend prepareAttempt(long id,String email,String purpose,int version) {
        var previous=jdbc.queryForList("SELECT * FROM account_email_code WHERE user_id=? AND purpose=?",id,purpose);
        String code;
        do {
            code=String.format(Locale.ROOT,"%06d",random.nextInt(1_000_000));
        } while(!previous.isEmpty()&&matches(previous.get(0),code));
        byte[] bytes=new byte[32];random.nextBytes(bytes);
        String challenge=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String hash=digest.hash(id,purpose,email,version,challenge,code);
        String attemptId=UUID.randomUUID().toString();
        jdbc.update("INSERT INTO account_email_send_attempt(user_id,purpose,attempt_id,target_email,auth_version,created_at) VALUES(?,?,?,?,?,CURRENT_TIMESTAMP) "
                        + "ON DUPLICATE KEY UPDATE attempt_id=VALUES(attempt_id),target_email=VALUES(target_email),auth_version=VALUES(auth_version),created_at=CURRENT_TIMESTAMP",
                id,purpose,attemptId,email,version);
        return new PreparedSend(id,purpose,email,version,attemptId,challenge,code,hash);
    }

    private void activateCode(PreparedSend prepared,boolean strict) {
        lock(prepared.userId());
        var users=jdbc.queryForList("SELECT email,enabled,auth_version FROM app_user WHERE id=?",prepared.userId());
        if(users.isEmpty()||!Boolean.TRUE.equals(users.get(0).get("enabled"))
                ||((Number)users.get(0).get("auth_version")).intValue()!=prepared.authVersion()) {
            log.warn("Email code sent but not activated due to account state change: userId={} purpose={}",prepared.userId(),prepared.purpose());
            if(strict)throw new BusinessException(HttpStatus.CONFLICT,"账号状态已变化，请刷新后重新发送验证码。");
            return;
        }
        if("RESET".equals(prepared.purpose())&&!prepared.email().equals(users.get(0).get("email"))) {
            log.warn("Reset code sent but not activated due to email change: userId={}",prepared.userId());
            return;
        }
        if("VERIFY".equals(prepared.purpose())
                &&jdbc.queryForObject("SELECT COUNT(*) FROM app_user WHERE email=? AND id<>?",Integer.class,prepared.email(),prepared.userId())>0) {
            log.warn("Verify code sent but not activated due to email conflict: userId={}",prepared.userId());
            if(strict)throw bad("该邮箱暂不可绑定，请使用其他邮箱或找回对应账号");
            return;
        }
        var attempts=jdbc.queryForList("SELECT attempt_id FROM account_email_send_attempt WHERE user_id=? AND purpose=?",
                String.class,prepared.userId(),prepared.purpose());
        if(attempts.isEmpty()||!prepared.attemptId().equals(attempts.get(0))) {
            // A newer send attempt superseded this slower SMTP delivery; never overwrite the newer code.
            log.warn("Stale email send attempt skipped activation: userId={} purpose={}",prepared.userId(),prepared.purpose());
            if(strict)throw new BusinessException(HttpStatus.CONFLICT,"已有更新的验证码发送请求，请以最新收到的验证码为准。");
            return;
        }
        jdbc.update("DELETE FROM account_email_code WHERE user_id=? AND purpose=?",prepared.userId(),prepared.purpose());
        jdbc.update("INSERT INTO account_email_code(user_id,purpose,target_email,challenge_id,code_hash,auth_version,expires_at) VALUES(?,?,?,?,?,?,?)",
                prepared.userId(),prepared.purpose(),prepared.email(),prepared.challenge(),prepared.codeHash(),
                prepared.authVersion(),Timestamp.from(Instant.now().plusSeconds(CODE_SECONDS)));
    }

    private void sendLimit(String action,String subject,String ip) {
        limit.consume("mail-ip",ip,3600,20);
        limit.cooldown("mail-code-"+action,subject,RESEND_SECONDS);
        limit.consume("mail-day-"+action,subject,86400,5);
    }
    private void requireMail() {
        if(!mail.ready())throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,"邮件服务暂不可用，请稍后重试或联系网站管理员。");
    }

    // Wrong-code counters must commit even when the HTTP response is a business error.
    // No account mutation happens before all checks pass.
    @Transactional(noRollbackFor=BusinessException.class)
    public void reset(String value,String code,String password,String ip) {
        limit.consume("reset-attempt",ip,3600,30);
        String email=email(value);
        List<Long> ids=jdbc.queryForList("SELECT id FROM app_user WHERE email=? AND enabled=TRUE",Long.class,email);
        if(ids.isEmpty())throw invalid();
        long id=ids.get(0);lock(id);
        var account=jdbc.queryForMap("SELECT username,email,phone,password_hash FROM app_user WHERE id=?",id);
        if(!email.equals(account.get("email")))throw invalid();
        verifyCode(id,"RESET",email,code);
        AccountPassword.validate(password,(String)account.get("username"),email,(String)account.get("phone"));
        if(encoder.matches(password,(String)account.get("password_hash")))throw bad("新密码不能与原密码相同");
        jdbc.update("UPDATE app_user SET password_hash=?,email_verified=TRUE,auth_version=auth_version+1,updated_at=CURRENT_TIMESTAMP WHERE id=?",encoder.encode(password),id);
        invalidate(id);
    }
    @Transactional(noRollbackFor=BusinessException.class)
    public void confirmEmail(UserPrincipal user,String value,String code,String ip) {
        limit.consume("verify-attempt",ip,3600,30);
        String target=email(value);lock(user.id());
        verifyCode(user.id(),"VERIFY",target,code);
        if(jdbc.queryForObject("SELECT COUNT(*) FROM app_user WHERE email=? AND id<>?",Integer.class,target,user.id())>0)
            throw bad("该邮箱暂不可绑定，请重新发送验证码验证其他邮箱");
        jdbc.update("UPDATE app_user SET email=?,email_verified=TRUE,auth_version=auth_version+1,updated_at=CURRENT_TIMESTAMP WHERE id=?",target,user.id());
        invalidate(user.id());
    }
    private void verifyCode(long id,String purpose,String email,String code) {
        var rows=jdbc.queryForList("SELECT c.* FROM account_email_code c JOIN app_user u ON u.id=c.user_id WHERE c.user_id=? AND c.purpose=? AND c.used_at IS NULL AND c.expires_at>CURRENT_TIMESTAMP AND c.attempts<? AND u.enabled=TRUE AND c.auth_version=u.auth_version FOR UPDATE",id,purpose,MAX_ATTEMPTS);
        if(rows.isEmpty())throw invalid();
        var row=rows.get(0);
        if(!email.equals(row.get("target_email"))||code==null||!code.matches("[0-9]{6}")||!matches(row,code)) {
            jdbc.update("UPDATE account_email_code SET attempts=attempts+1 WHERE user_id=? AND purpose=?",id,purpose);
            throw invalid();
        }
    }
    private boolean matches(Map<String,Object> row,String code) {
        return digest.matches((String)row.get("code_hash"),((Number)row.get("user_id")).longValue(),
                (String)row.get("purpose"),(String)row.get("target_email"),((Number)row.get("auth_version")).intValue(),
                (String)row.get("challenge_id"),code);
    }
    @Transactional
    public void change(UserPrincipal user,String oldPassword,String password,String ip) {
        limit.consume("password-change",Long.toString(user.id()),3600,10);lock(user.id());
        var row=jdbc.queryForMap("SELECT username,email,phone,password_hash FROM app_user WHERE id=?",user.id());
        if(oldPassword==null||!encoder.matches(oldPassword,(String)row.get("password_hash")))throw bad("当前密码不正确");
        AccountPassword.validate(password,(String)row.get("username"),(String)row.get("email"),(String)row.get("phone"));
        if(encoder.matches(password,(String)row.get("password_hash")))throw bad("新密码不能与原密码相同");
        jdbc.update("UPDATE app_user SET password_hash=?,auth_version=auth_version+1,updated_at=CURRENT_TIMESTAMP WHERE id=?",encoder.encode(password),user.id());
        invalidate(user.id());
    }
    private void invalidate(long id) {
        jdbc.update("UPDATE account_email_code SET used_at=CURRENT_TIMESTAMP WHERE user_id=? AND used_at IS NULL",id);
        jdbc.update("UPDATE account_mail_token SET used_at=CURRENT_TIMESTAMP WHERE user_id=? AND used_at IS NULL",id);
        jdbc.update("DELETE FROM account_email_send_attempt WHERE user_id=?",id);
    }
    private void lock(long id) {jdbc.queryForObject("SELECT id FROM app_user WHERE id=? FOR UPDATE",Long.class,id);}
    private String email(String value) {
        if(value==null)throw bad("请输入有效邮箱");
        String email=value.trim().toLowerCase(Locale.ROOT);
        if(email.length()>120||!email.matches("^[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)+$"))throw bad("请输入有效邮箱");
        return email;
    }
    private BusinessException invalid() {return bad("验证码错误、已失效或尝试次数过多，请重新发送。");}
    private BusinessException bad(String text) {return new BusinessException(HttpStatus.BAD_REQUEST,text);}
}

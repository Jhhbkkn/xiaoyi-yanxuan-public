package com.xiaoyi.yanxuan;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xiaoyi.yanxuan.account.*;
import com.xiaoyi.yanxuan.operations.*;
import com.xiaoyi.yanxuan.security.UserPrincipal;
import com.xiaoyi.yanxuan.university.SourceEntryService;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties={"app.mail.enabled=true","spring.mail.username=sender@example.test","spring.mail.password=not-real","app.mail.from=sender@example.test"})
@AutoConfigureMockMvc @Transactional
class AccountOperationsIntegrationTests {
    @Autowired MockMvc mvc; @Autowired JdbcTemplate jdbc; @Autowired ObjectMapper mapper;
    @Autowired org.mybatis.spring.SqlSessionTemplate sqlSession;
    @Autowired EmailCodeDigest codeDigest;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactions;
    @Autowired PasswordEncoder encoder; @Autowired AiOperations ai; @Autowired OperationAudit audit;
    @Autowired com.xiaoyi.yanxuan.assistant.AiProperties properties;
    @Autowired SourceEntryService entries;
    @MockitoBean JavaMailSender sender;
    private static final AtomicLong SEQ=new AtomicLong(50000);
    private UserPrincipal alice,bob,admin; private String ip;
    @BeforeEach void setup(){reset(sender);long n=SEQ.incrementAndGet();ip="test-"+n;
        alice=account("recover"+n,"alice"+n+"@example.test",false);
        bob=account("other"+n,"bob"+n+"@example.test",false);
        admin=account("manager"+n,"admin"+n+"@example.test",true);
    }
    private UserPrincipal account(String name,String email,boolean admin){
        jdbc.update("INSERT INTO app_user(username,email,password_hash,display_name) VALUES(?,?,?,?)",name,email,encoder.encode("Initial!234"),name);
        long id=jdbc.queryForObject("SELECT id FROM app_user WHERE username=?",Long.class,name);
        jdbc.update("INSERT INTO user_role(user_id,role_id) SELECT ?,id FROM role WHERE code='USER'",id);
        if(admin)jdbc.update("INSERT INTO user_role(user_id,role_id) SELECT ?,id FROM role WHERE code='ADMIN'",id);
        return new UserPrincipal(id,name,"",email,name,true,admin?List.of("USER","ADMIN"):List.of("USER"));
    }
    private JsonNode call(MockHttpServletRequestBuilder request,Object body,int status) throws Exception {
        sqlSession.clearCache(); // MockMvc requests share the outer test transaction; real requests use fresh sessions.
        if(body!=null)request.contentType("application/json").content(mapper.writeValueAsBytes(body));
        return mapper.readTree(mvc.perform(request.with(r->{r.setRemoteAddr(ip);return r;})).andExpect(status().is(status)).andReturn().getResponse().getContentAsString());
    }
    private String login(UserPrincipal u,String password) throws Exception{return call(post("/api/auth/login"),Map.of("identity",u.getUsername(),"password",password,"role","USER"),200).path("data").path("accessToken").asText();}
    private String sentCode(){
        var captor=ArgumentCaptor.forClass(SimpleMailMessage.class);verify(sender,atLeastOnce()).send(captor.capture());
        String text=captor.getValue().getText();var match=java.util.regex.Pattern.compile("(?m)^([0-9]{6})$").matcher(text);
        assertTrue(match.find());assertFalse(text.contains("http://"));assertFalse(text.contains("https://"));assertFalse(text.contains("#token="));return match.group(1);
    }
    private String requestReset() throws Exception {
        var result=call(post("/api/account/forgot-password"),Map.of("email",alice.email()),200);
        assertEquals(600,result.path("data").path("expiresIn").asInt());assertEquals(60,result.path("data").path("resendAfter").asInt());
        assertFalse(result.path("data").has("code"));return sentCode();
    }
    private Map<String,Object> resetBody(String code,String password){return Map.of("email",alice.email(),"code",code,"password",password);}
    private void seedCode(UserPrincipal user,String purpose,String email,String code,int seconds){
        byte[] bytes=new byte[32];new java.security.SecureRandom().nextBytes(bytes);String challenge=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        int version=jdbc.queryForObject("SELECT auth_version FROM app_user WHERE id=?",Integer.class,user.id());
        jdbc.update("INSERT INTO account_email_code(user_id,purpose,target_email,challenge_id,code_hash,auth_version,expires_at) VALUES(?,?,?,?,?,?,?)",user.id(),purpose,email,challenge,codeDigest.hash(user.id(),purpose,email,version,challenge,code),version,Timestamp.from(Instant.now().plusSeconds(seconds)));
    }
    private void allowResend(){
        var tx=new org.springframework.transaction.support.TransactionTemplate(transactions);tx.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.executeWithoutResult(ignored->jdbc.update("UPDATE request_rate_bucket SET expires_at=? WHERE bucket_key=?",Timestamp.from(Instant.now().minusSeconds(1)),OperationAudit.hash("cooldown:mail-code-reset:"+alice.email())));
    }
    @Test void resetCodeIsSingleUseAndStoredAsASecretKeyedDigestAndRevokesOldLogins() throws Exception {
        String old=login(alice,"Initial!234"),code=requestReset();
        String hash=jdbc.queryForObject("SELECT code_hash FROM account_email_code WHERE user_id=?",String.class,alice.id());
        assertTrue(hash.matches("[0-9a-f]{64}"));assertNotEquals(code,hash);assertNotEquals(OperationAudit.hash(code),hash);
        call(post("/api/account/reset-password"),resetBody(code,"Changed!567"),200);
        call(get("/api/auth/me").header("Authorization","Bearer "+old),null,401);
        call(post("/api/account/reset-password"),resetBody(code,"Again!567"),400);
        call(post("/api/auth/login"),Map.of("identity",alice.username(),"password","Initial!234","role","USER"),401);
        assertFalse(login(alice,"Changed!567").isBlank());
        assertEquals(Boolean.TRUE,jdbc.queryForObject("SELECT email_verified FROM app_user WHERE id=?",Boolean.class,alice.id()));
    }
    @Test void forgotDoesNotDiscloseUnknownDisabledAccountsOrMailFailure() throws Exception {
        doThrow(new MailSendException("sensitive provider detail")).when(sender).send(any(SimpleMailMessage.class));
        var known=call(post("/api/account/forgot-password"),Map.of("email",alice.email()),200);
        var unknown=call(post("/api/account/forgot-password"),Map.of("email","absent"+SEQ.get()+"@example.test"),200);
        jdbc.update("UPDATE app_user SET enabled=FALSE WHERE id=?",bob.id());
        var disabled=call(post("/api/account/forgot-password"),Map.of("email",bob.email()),200);
        assertEquals(known,unknown);assertEquals(known,disabled);assertFalse(known.toString().contains("sensitive"));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM account_email_code WHERE user_id=?",Integer.class,alice.id()));
    }
    @Test void expiryWrongPurposeMalformedCodeAndRateLimitsAreEnforced() throws Exception {
        String code=requestReset();
        call(post("/api/account/confirm-email").with(user(alice)),Map.of("email",alice.email(),"code",code),400);
        call(post("/api/account/confirm-email"),Map.of("email",alice.email(),"code",code),401);
        call(post("/api/account/reset-password"),resetBody("12345x","Changed!567"),400);
        jdbc.update("UPDATE account_email_code SET expires_at=? WHERE user_id=?",Timestamp.from(Instant.now().minusSeconds(1)),alice.id());
        call(post("/api/account/reset-password"),resetBody(code,"Changed!567"),400);
        call(post("/api/account/forgot-password"),Map.of("email",alice.email()),429);
    }
    @Test void bindingRequiresPasswordAndOnlyChangesEmailAfterTheSixDigitCode() throws Exception {
        String old=login(alice,"Initial!234"),target="new"+SEQ.get()+"@example.test";
        call(post("/api/account/verify-email").with(user(alice)),Map.of("email",target,"password","wrong"),400);
        call(post("/api/account/verify-email").with(user(bob)),Map.of("email",target,"password","Initial!234"),200);
        String code=sentCode(),bobOld=login(bob,"Initial!234");
        assertEquals(bob.email(),jdbc.queryForObject("SELECT email FROM app_user WHERE id=?",String.class,bob.id()));
        call(post("/api/account/confirm-email").with(user(alice)),Map.of("email",target,"code",code),400);
        call(post("/api/account/confirm-email").with(user(bob)),Map.of("email",target,"code",code),200);
        assertEquals(target,jdbc.queryForObject("SELECT email FROM app_user WHERE id=?",String.class,bob.id()));
        call(get("/api/auth/me").header("Authorization","Bearer "+bobOld),null,401);
        call(get("/api/auth/me").header("Authorization","Bearer "+old),null,200);
        call(post("/api/account/confirm-email").with(user(bob)),Map.of("email",target,"code",code),400);
    }
    @Test void passwordChangeRequiresCurrentPasswordAndInvalidatesRecoveryCodes() throws Exception {
        String code=requestReset(),old=login(alice,"Initial!234");
        call(post("/api/account/change-password").with(user(alice)),Map.of("oldPassword","wrong","password","Changed!567"),400);
        call(post("/api/account/change-password").with(user(alice)),Map.of("oldPassword","Initial!234","password","aaaaaaaa"),400);
        call(post("/api/account/change-password").with(user(alice)),Map.of("oldPassword","Initial!234","password","Changed!567"),200);
        call(get("/api/auth/me").header("Authorization","Bearer "+old),null,401);
        call(post("/api/account/reset-password"),resetBody(code,"Again!567"),400);
    }
    @Test void resendingReplacesTheOldCodeAndNewCodesRemainUsable() throws Exception {
        String old=requestReset();allowResend();String current=requestReset();assertNotEquals(old,current);
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM account_email_code WHERE user_id=? AND purpose='RESET'",Integer.class,alice.id()));
        call(post("/api/account/reset-password"),resetBody(old,"Changed!567"),400);
        call(post("/api/account/reset-password"),resetBody(current,"Changed!567"),200);
    }
    @Test void failedResendKeepsThePreviousDeliveredCode() throws Exception {
        String old=requestReset();String hash=jdbc.queryForObject("SELECT code_hash FROM account_email_code WHERE user_id=?",String.class,alice.id());allowResend();
        doThrow(new MailSendException("test failure")).when(sender).send(any(SimpleMailMessage.class));
        call(post("/api/account/forgot-password"),Map.of("email",alice.email()),200);
        assertEquals(hash,jdbc.queryForObject("SELECT code_hash FROM account_email_code WHERE user_id=?",String.class,alice.id()));
        call(post("/api/account/reset-password"),resetBody(old,"Changed!567"),200);
    }
    @Test void leadingZeroCodesWorkAndRetiredLinkPayloadsCannotBeRedeemed() throws Exception {
        seedCode(alice,"RESET",alice.email(),"001234",600);
        call(post("/api/account/reset-password"),Map.of("token","old-link-token","password","Changed!567"),400);
        call(post("/api/account/reset-password"),resetBody("001234","Changed!567"),200);
    }
    @Test void aValidCodeIsNotBurnedByAnInvalidNewPassword() throws Exception {
        seedCode(alice,"RESET",alice.email(),"001234",600);
        call(post("/api/account/reset-password"),resetBody("001234","aaaaaaaa"),400);
        call(post("/api/account/reset-password"),resetBody("001234","Changed!567"),200);
    }
    @Test void bindingCodeIsBoundToItsEmailAndResetPurposeCannotBeUsedInstead() throws Exception {
        String target="target"+SEQ.get()+"@example.test";seedCode(alice,"VERIFY",target,"012345",600);
        call(post("/api/account/confirm-email").with(user(alice)),Map.of("email","wrong@example.test","code","012345"),400);
        call(post("/api/account/reset-password"),resetBody("012345","Changed!567"),400);
        call(post("/api/account/confirm-email").with(user(alice)),Map.of("email",target,"code","012345"),200);
    }
    @Test @Transactional(propagation=org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void fiveWrongCodesPersistAcrossFailedRequestsAndLockOutEvenTheCorrectCode() throws Exception {
        try {
            seedCode(alice,"RESET",alice.email(),"012345",600);
            for(int i=0;i<5;i++)call(post("/api/account/reset-password"),resetBody("654321","Changed!567"),400);
            assertEquals(5,jdbc.queryForObject("SELECT attempts FROM account_email_code WHERE user_id=?",Integer.class,alice.id()));
            call(post("/api/account/reset-password"),resetBody("012345","Changed!567"),400);
            assertFalse(login(alice,"Initial!234").isBlank());
        } finally {jdbc.update("DELETE FROM app_user WHERE id IN (?,?,?)",alice.id(),bob.id(),admin.id());}
    }
    @Test void adminRoutesRejectUsersAndDisableRestoreCannotReviveOldToken() throws Exception {
        String old=login(alice,"Initial!234");
        call(get("/api/admin/operations/users").with(user(alice)),null,403);
        call(get("/api/admin/operations/users"),null,401);
        call(patch("/api/admin/operations/users/"+alice.id()).with(user(admin)),Map.of("enabled",false,"reason","测试停用"),200);
        call(get("/api/auth/me").header("Authorization","Bearer "+old),null,401);
        call(patch("/api/admin/operations/users/"+alice.id()).with(user(admin)),Map.of("enabled",true,"reason","测试恢复"),200);
        call(get("/api/auth/me").header("Authorization","Bearer "+old),null,401);
        assertFalse(login(alice,"Initial!234").isBlank());
        call(patch("/api/admin/operations/users/"+admin.id()).with(user(admin)),Map.of("enabled",false,"reason","不可停用管理员"),400);
        String users=call(get("/api/admin/operations/users").with(user(admin)),null,200).toString();assertFalse(users.contains("password_hash"));assertFalse(users.contains("Initial!234"));
    }
    @Test void feedbackIsPrivateAndAdminReplyIsAudited() throws Exception {
        call(post("/api/feedback").with(user(alice)),Map.of("category","DATA","content","测试资料问题","pagePath","/schools/test"),200);
        var mine=call(get("/api/feedback").with(user(alice)),null,200);long id=mine.path("data").path("records").get(0).path("id").asLong();
        assertEquals(0,call(get("/api/feedback").with(user(bob)),null,200).path("data").path("total").asInt());
        call(patch("/api/admin/operations/feedback/"+id).with(user(admin)),Map.of("status","RESOLVED","reply","已核对，感谢反馈。","reason","完成核对"),200);
        assertEquals("RESOLVED",call(get("/api/feedback").with(user(alice)),null,200).path("data").path("records").get(0).path("status_text").asText());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM operation_audit WHERE action_name='FEEDBACK_REPLY' AND actor_id=?",Integer.class,admin.id()));
        call(post("/api/feedback").with(user(alice)),Map.of("category","BUG","content","x","pagePath","//external.test"),400);
    }
    @Test void persistentAiBudgetPauseAndTokenUsageSurviveServiceRecreation() throws Exception {
        ai.update(admin.id(),false,1,2,"测试额度");ai.reserve(alice.id());ai.finish(alice.id(),ai.currentDay(),true,200,30);
        var recreated=new AiOperations(jdbc,properties,audit);
        assertEquals(HttpStatus.TOO_MANY_REQUESTS,assertThrows(com.xiaoyi.yanxuan.common.BusinessException.class,()->recreated.reserve(alice.id())).getStatus());
        recreated.reserve(bob.id());recreated.finish(bob.id(),ai.currentDay(),false,0,0);
        assertThrows(com.xiaoyi.yanxuan.common.BusinessException.class,()->recreated.reserve(admin.id()));
        assertEquals(200,jdbc.queryForObject("SELECT input_tokens FROM ai_usage_daily WHERE user_id=?",Integer.class,alice.id()));
        recreated.update(admin.id(),true,10,20,"暂停测试");assertTrue(recreated.paused());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE,assertThrows(com.xiaoyi.yanxuan.common.BusinessException.class,()->recreated.reserve(admin.id())).getStatus());
    }
    @Test void sourceCorrectionPreservesOriginalAndSharedScopeAndRejectsStaleEdits() throws Exception {
        String name="修正测试"+SEQ.get(),key="COR-"+SEQ.get();
        jdbc.update("INSERT INTO source_school_record(school_name,original_json,is_985,is_211) VALUES(?,'{}',FALSE,FALSE)",name);
        jdbc.update("INSERT INTO source_college_record(school_name,college_name) VALUES(?,'学院')",name);
        jdbc.update("INSERT INTO source_major_record(record_key,school_name,college_name,major_code,major_name) VALUES(?,?,'学院','081200','测试专业')",key,name);
        jdbc.update("INSERT INTO source_shared_record(school_name,shared_key,field_name,raw_value,scope_description) VALUES(?,'S','27拟招生人数','30','两方向共享')",name);
        jdbc.update("INSERT INTO source_major_field(record_key,field_name,shared_school,shared_key,detail_json) VALUES(?,'27拟招生人数',?,'S','{}')",key,name);
        String before=entries.context(List.of(key),null,null,2028).entries().get(0).provenance().snapshotSha256();
        JsonNode field=call(get("/api/admin/operations/fields").param("school",name).with(user(admin)),null,200).path("data").path("records").get(0);
        Map<String,Object> edit=new HashMap<>(Map.of("school",name,"recordId",key,"field","27拟招生人数","raw","31","reason","官方资料需核对","sourceUrl","https://example.test/notice","fingerprint",field.path("fingerprint").asText(),"revision",0,"restore",false));
        call(put("/api/admin/operations/fields").with(user(admin)),edit,200);
        var entry=entries.context(List.of(key),null,null,2028).entries().get(0);var metric=entry.enrollmentPlan().metrics().get("拟招生人数");
        assertEquals("31",metric.raw());assertEquals("两方向共享",metric.sharedScope());assertFalse(metric.comparable());assertNull(metric.numericValue());assertTrue(metric.status().contains("待核对"));assertNotEquals(before,entry.provenance().snapshotSha256());
        assertEquals("30",jdbc.queryForObject("SELECT raw_value FROM source_shared_record WHERE school_name=?",String.class,name));
        call(put("/api/admin/operations/fields").with(user(admin)),edit,409);
        jdbc.update("UPDATE source_shared_record SET raw_value='32' WHERE school_name=?",name);
        var after=entries.context(List.of(key),null,null,2028).entries().get(0).enrollmentPlan().metrics().get("拟招生人数");assertEquals("32",after.raw());
        field=call(get("/api/admin/operations/fields").param("school",name).with(user(admin)),null,200).path("data").path("records").get(0);assertTrue(field.path("conflict").asBoolean());
        edit.put("revision",field.path("revision").asInt());edit.put("fingerprint",field.path("fingerprint").asText());edit.put("restore",true);
        call(put("/api/admin/operations/fields").with(user(admin)),edit,200);
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM source_field_override WHERE school_name=?",Integer.class,name));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM operation_audit WHERE target_key LIKE ?",Integer.class,name+"/%"));
    }
    @Test void aSignedTokenCannotAuthenticateADifferentUserId() throws Exception {
        byte[] key=Base64.getDecoder().decode("dGVzdC1vbmx5LWtleS10aGF0LWlzLWxvbmdlci10aGFuLTMyaXRlcw==");
        String wrong=io.jsonwebtoken.Jwts.builder().subject(alice.username()).claim("uid",bob.id()).claim("av",0)
            .expiration(Date.from(Instant.now().plusSeconds(100))).signWith(io.jsonwebtoken.security.Keys.hmacShaKeyFor(key)).compact();
        call(get("/api/auth/me").header("Authorization","Bearer "+wrong),null,401);
    }

    @Test void mailDiagnosticIsAdminOnlyAndCanOnlySendToTheConfiguredSender() throws Exception {
        call(post("/api/admin/operations/mail/test").with(user(alice)),Map.of(),403);
        verifyNoInteractions(sender);
        call(post("/api/admin/operations/mail/test").with(user(admin)),Map.of("to","ignored@example.test"),200);
        var captor=ArgumentCaptor.forClass(SimpleMailMessage.class);verify(sender).send(captor.capture());
        assertArrayEquals(new String[]{"sender@example.test"},captor.getValue().getTo());
        call(post("/api/admin/operations/mail/test").with(user(admin)),Map.of(),429);
    }

    @Test @Transactional(propagation=org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void concurrentRequestsCannotConsumeTheSameResetCodeTwice() throws Exception {
        var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            String code=requestReset();
            var gate=new java.util.concurrent.CountDownLatch(1);
            var tasks=new ArrayList<java.util.concurrent.Future<Integer>>();
            for(int i=0;i<2;i++)tasks.add(pool.submit(()->{gate.await();return mvc.perform(post("/api/account/reset-password").with(r->{r.setRemoteAddr(ip);return r;}).contentType("application/json").content(mapper.writeValueAsBytes(resetBody(code,"Concurrent!567")))).andReturn().getResponse().getStatus();}));
            gate.countDown();var statuses=new ArrayList<Integer>();for(var task:tasks)statuses.add(task.get(10,java.util.concurrent.TimeUnit.SECONDS));
            statuses.sort(Integer::compareTo);assertEquals(List.of(200,400),statuses);
        } finally {pool.shutdownNow();jdbc.update("DELETE FROM app_user WHERE id IN (?,?,?)",alice.id(),bob.id(),admin.id());}
    }

    @Test @Transactional(propagation=org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void concurrentReservationsCannotExceedThePersistentGlobalBudget() throws Exception {
        var pool=java.util.concurrent.Executors.newFixedThreadPool(3);var original=ai.control();
        try {
            ai.update(admin.id(),false,1,2,"并发额度测试");var gate=new java.util.concurrent.CountDownLatch(1);
            var tasks=new ArrayList<java.util.concurrent.Future<Boolean>>();
            for(long id:List.of(alice.id(),bob.id(),admin.id()))tasks.add(pool.submit(()->{gate.await();try{ai.reserve(id);return true;}catch(com.xiaoyi.yanxuan.common.BusinessException error){assertEquals(HttpStatus.TOO_MANY_REQUESTS,error.getStatus());return false;}}));
            gate.countDown();int successes=0;for(var task:tasks)if(task.get(10,java.util.concurrent.TimeUnit.SECONDS))successes++;
            assertEquals(2,successes);
        } finally {pool.shutdownNow();ai.update(admin.id(),original.paused(),original.userDailyLimit(),original.dailyLimit(),"恢复测试设置");jdbc.update("DELETE FROM ai_usage_daily WHERE user_id IN (?,?,?)",alice.id(),bob.id(),admin.id());jdbc.update("DELETE FROM operation_audit WHERE actor_id=?",admin.id());jdbc.update("DELETE FROM app_user WHERE id IN (?,?,?)",alice.id(),bob.id(),admin.id());}
    }
}

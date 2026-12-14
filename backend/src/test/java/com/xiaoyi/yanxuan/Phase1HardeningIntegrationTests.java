package com.xiaoyi.yanxuan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xiaoyi.yanxuan.account.AccountService;
import com.xiaoyi.yanxuan.account.MailDelivery;
import com.xiaoyi.yanxuan.config.JwtProperties;
import com.xiaoyi.yanxuan.security.JwtService;
import com.xiaoyi.yanxuan.workspace.ComparisonRefResolver;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(Phase1HardeningIntegrationTests.MailStubConfig.class)
class Phase1HardeningIntegrationTests {
    @TestConfiguration
    static class MailStubConfig {
        static final AtomicReference<Runnable> BEFORE_SEND = new AtomicReference<>();
        static volatile boolean FAIL_NEXT = false;
        static volatile String LAST_CODE = null;

        @Bean
        @Primary
        MailDelivery stubMailDelivery(org.springframework.beans.factory.ObjectProvider<org.springframework.mail.javamail.JavaMailSender> senders) {
            return new MailDelivery(senders, true, "stub@example.test", "stub@example.test", "stub-pass") {
                @Override
                public boolean ready() {
                    return true;
                }

                @Override
                public String senderAddress() {
                    return "stub@example.test";
                }

                @Override
                public void sendCode(String to, String purpose, String code) {
                    Runnable hook = BEFORE_SEND.getAndSet(null);
                    if (hook != null) hook.run();
                    if (FAIL_NEXT) {
                        FAIL_NEXT = false;
                        throw new MailSendException("Simulated SMTP outage");
                    }
                    LAST_CODE = code;
                }
            };
        }
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtProperties jwtProperties;
    @Autowired JwtService jwtService;
    @Autowired AccountService accountService;
    @Autowired ComparisonRefResolver resolver;

    private String registerAndLogin(String email, String password) throws Exception {
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("identity", email, "password", password))))
                .andExpect(status().isOk());
        return loginToken(email, password);
    }

    private String loginToken(String identity, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("identity", identity, "password", password, "role", "USER"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).path("data").path("accessToken").asText();
    }

    @Test
    void singleSessionLogoutRevokesOnlyCurrentJtiAndPreservesOtherSessions() throws Exception {
        String email = "jti-user@example.test";
        String tokenA = registerAndLogin(email, "Pass1234!");
        String tokenB = loginToken(email, "Pass1234!");

        assertThat(jwtService.parseClaims(tokenA).getId()).isNotBlank();
        assertThat(jwtService.parseClaims(tokenB).getId()).isNotBlank().isNotEqualTo(jwtService.parseClaims(tokenA).getId());

        mvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("已退出当前登录会话"));

        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(email));
    }

    @Test
    void legacyTokenWithoutJtiTransitionsSmoothlyWithoutBumpingAuthVersion() throws Exception {
        String email = "legacy-jti@example.test";
        String modernToken = registerAndLogin(email, "Pass1234!");
        var row = jdbc.queryForMap("SELECT id, username, auth_version FROM app_user WHERE email=?", email);
        long userId = ((Number) row.get("id")).longValue();
        String username = (String) row.get("username");
        int authVersion = ((Number) row.get("auth_version")).intValue();

        byte[] decoded = Base64.getDecoder().decode(jwtProperties.secret());
        SecretKey key = Keys.hmacShaKeyFor(decoded);
        Instant now = Instant.now();
        String legacyToken = Jwts.builder()
                .subject(username)
                .claim("uid", userId)
                .claim("av", authVersion)
                .claim("roles", List.of("USER"))
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(300)))
                .signWith(key)
                .compact();

        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + legacyToken))
                .andExpect(status().isOk());
        mvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + legacyToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("已在当前客户端退出登录（旧令牌将在原有效期结束后自动失效）"));
        // Modern session remains valid because auth_version was not incremented.
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + modernToken))
                .andExpect(status().isOk());
    }

    @Test
    void authValidatesSizeBoundsAndRateLimitsRepeatedLoginAttempts() throws Exception {
        String tooLongIdentity = "a".repeat(121) + "@example.test";
        String tooLongPassword = "A1".repeat(40);
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("identity", tooLongIdentity, "password", "Pass1234!", "role", "USER"))))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("identity", "ok-size@example.test", "password", tooLongPassword))))
                .andExpect(status().isBadRequest());

        String victim = "ratelimit-login@example.test";
        registerAndLogin(victim, "Pass1234!");
        for (int i = 0; i < 14; i++) {
            mvc.perform(post("/api/auth/login")
                            .with(req -> { req.setRemoteAddr("10.0.0.88"); return req; })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(mapper.writeValueAsString(Map.of("identity", victim, "password", "Wrong999!", "role", "USER"))))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/login")
                        .with(req -> { req.setRemoteAddr("10.0.0.88"); return req; })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("identity", victim, "password", "Wrong999!", "role", "USER"))))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void workspaceImportEnforcesBatchBoundsAndBodySizeLimit() throws Exception {
        String token = registerAndLogin("import-bounds@example.test", "Pass1234!");
        List<Map<String, Object>> schemes = new ArrayList<>();
        for (int i = 0; i < 51; i++) {
            schemes.add(Map.of("clientKey", "k-" + i, "title", "方案" + i, "entries", List.of()));
        }
        mvc.perform(post("/api/workspace/import/precheck")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("mode", "CURRENT_ONLY", "comparisonSchemes", schemes))))
                .andExpect(status().isBadRequest());

        String oversized = "{\"mode\":\"CURRENT_ONLY\",\"pad\":\"" + "x".repeat(520 * 1024) + "\"}";
        mvc.perform(post("/api/workspace/import/precheck")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(oversized.getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isPayloadTooLarge());
        mvc.perform(post("/api/workspace/import")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(oversized.getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isPayloadTooLarge());
    }

    @Test
    void smtpTwoPhasePreservesExistingCodeOnFailureAndSkipsStaleSlowAttempt() throws Exception {
        String email = "smtp-guard@example.test";
        registerAndLogin(email, "Pass1234!");
        long userId = jdbc.queryForObject("SELECT id FROM app_user WHERE email=?", Long.class, email);

        MailStubConfig.FAIL_NEXT = false;
        accountService.requestReset(email, "10.0.0.51");
        String firstCode = MailStubConfig.LAST_CODE;
        assertThat(firstCode).matches("[0-9]{6}");

        // Clear cooldown bucket so we can simulate another attempt immediately.
        jdbc.update("DELETE FROM request_rate_bucket");
        MailStubConfig.FAIL_NEXT = true;
        accountService.requestReset(email, "10.0.0.51");
        // First code must still be active and unchanged after SMTP failure.
        String storedHashAfterFailure = jdbc.queryForObject(
                "SELECT code_hash FROM account_email_code WHERE user_id=? AND purpose='RESET'",
                String.class, userId);

        // Simulate a newer send attempt superseding an in-flight slower SMTP delivery before phase 2 activation.
        jdbc.update("DELETE FROM request_rate_bucket");
        MailStubConfig.BEFORE_SEND.set(() -> jdbc.update(
                "UPDATE account_email_send_attempt SET attempt_id = 'newer-attempt-id' WHERE user_id=? AND purpose='RESET'",
                userId));
        accountService.requestReset(email, "10.0.0.51");
        String storedHashAfterStale = jdbc.queryForObject(
                "SELECT code_hash FROM account_email_code WHERE user_id=? AND purpose='RESET'",
                String.class, userId);
        assertThat(storedHashAfterStale).isEqualTo(storedHashAfterFailure);

        // The preserved firstCode still works to reset the password.
        accountService.reset(email, firstCode, "NewPass567!", "10.0.0.51");
    }

    @Test
    void protocolErrorsReturn405And415InsteadOf500() throws Exception {
        mvc.perform(delete("/api/health"))
                .andExpect(status().isMethodNotAllowed());
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("not-json"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void comparisonRefResolverRecognizesAdmissionRatioMetricYear() {
        try {
            jdbc.update("INSERT INTO source_school_record(school_name, original_json, province, city, is_985, is_211, is_double_first_class) "
                    + "VALUES('口径测试大学', '{}', '北京', '北京', FALSE, FALSE, FALSE)");
            jdbc.update("INSERT INTO source_college_record(school_name, college_name, campus) VALUES('口径测试大学', '计算机学院', NULL)");
            jdbc.update("INSERT INTO source_major_record(record_key, school_name, college_name, major_code, major_name, public_subject, subject_json) "
                    + "VALUES('METRIC-RATIO-01', '口径测试大学', '计算机学院', '081200', '计算机科学与技术', '11', '{}')");
            jdbc.update("INSERT INTO source_major_field(record_key, field_name, raw_value, numeric_value, status_text, detail_json) "
                    + "VALUES('METRIC-RATIO-01', '26复录比', '1.2', 1.2, NULL, '{}')");

            var canonical = resolver.resolve(List.of("METRIC-RATIO-01")).get("METRIC-RATIO-01");
            assertThat(canonical).isNotNull();
            assertThat(canonical.dataYear()).isEqualTo(2026);
        } finally {
            jdbc.update("DELETE FROM source_major_field WHERE record_key = 'METRIC-RATIO-01'");
            jdbc.update("DELETE FROM source_major_record WHERE record_key = 'METRIC-RATIO-01'");
            jdbc.update("DELETE FROM source_college_record WHERE school_name = '口径测试大学'");
            jdbc.update("DELETE FROM source_school_record WHERE school_name = '口径测试大学'");
        }
    }
}

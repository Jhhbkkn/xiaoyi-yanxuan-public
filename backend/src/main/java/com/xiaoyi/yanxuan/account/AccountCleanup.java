package com.xiaoyi.yanxuan.account;

import java.sql.Timestamp;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
@EnableScheduling
public class AccountCleanup {
    private static final Logger log = LoggerFactory.getLogger(AccountCleanup.class);
    private final JdbcTemplate jdbc;

    public AccountCleanup(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Scheduled(initialDelay = 600000, fixedDelay = 3600000)
    public void expired() {
        try {
            jdbc.update("DELETE FROM account_email_code WHERE expires_at < CURRENT_TIMESTAMP");
            jdbc.update("DELETE FROM account_mail_token WHERE expires_at < CURRENT_TIMESTAMP");
            jdbc.update("DELETE FROM request_rate_bucket WHERE expires_at < CURRENT_TIMESTAMP");
            jdbc.update("DELETE FROM revoked_jwt_token WHERE expires_at < CURRENT_TIMESTAMP");
            jdbc.update("DELETE FROM account_email_send_attempt WHERE created_at < ?",
                    Timestamp.from(Instant.now().minusSeconds(86400)));
        } catch (Exception exception) {
            log.warn("Expired account record cleanup failed: {}", exception.getClass().getSimpleName());
        }
    }
}

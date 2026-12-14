package com.xiaoyi.yanxuan;

import com.xiaoyi.yanxuan.config.ProductionSafetyConfig;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.assertj.core.api.Assertions.assertThat;

class ProductionSafetyConfigTests {
    private ApplicationContextRunner production() {
        byte[] key = new byte[48];
        new java.security.SecureRandom().nextBytes(key);
        return new ApplicationContextRunner()
                .withPropertyValues("spring.profiles.active=prod",
                        "app.jwt.secret=" + Base64.getEncoder().encodeToString(key),
                        "spring.datasource.url=jdbc:mysql://localhost:3306/xiaoyi",
                        "spring.datasource.password=acceptance-test-only",
                        "app.cors.allowed-origins=https://example.com,https://www.example.com")
                .withUserConfiguration(ProductionSafetyConfig.class);
    }

    @Test void validProductionSettingsAreAccepted() {
        production().run(context -> assertThat(context).hasNotFailed());
    }
    @Test void missingShortAndNonBase64KeysAreRejected() {
        for (String secret : new String[]{"", "c2hvcnQ=", "not-base64!"}) {
            production().withPropertyValues("app.jwt.secret=" + secret)
                    .run(context -> assertThat(context).hasFailed());
        }
    }
    @Test void memoryDatabaseAndEmptyPasswordAreRejected() {
        production().withPropertyValues("spring.datasource.url=jdbc:h2:mem:test")
                .run(context -> assertThat(context).hasFailed());
        production().withPropertyValues("spring.datasource.password=")
                .run(context -> assertThat(context).hasFailed());
    }
    @Test void insecureWildcardAndMalformedOriginsAreRejected() {
        for (String origin : new String[]{"", "*", "http://example.com", "https://localhost", "https://127.0.0.1",
                "https://example.com/path", "https://example.com#fragment", "https://user@example.com", "https://example.com,"}) {
            production().withPropertyValues("app.cors.allowed-origins=" + origin)
                    .run(context -> assertThat(context).hasFailed());
        }
    }
    @Test void developmentProfileIsUnaffected() {
        new ApplicationContextRunner().withUserConfiguration(ProductionSafetyConfig.class)
                .run(context -> assertThat(context).doesNotHaveBean(ProductionSafetyConfig.class));
    }
}

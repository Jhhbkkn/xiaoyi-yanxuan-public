package com.xiaoyi.yanxuan;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.assertThat;

/** Uses actual Tomcat error dispatch rather than MockMvc's simplified response handling. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SecurityHttpIntegrationTests {
    @Autowired TestRestTemplate http;
    @Autowired JdbcTemplate jdbc;

    @Test void anonymousRequestsReturnStructured401OverHttp() {
        var response = http.getForEntity("/api/profile", JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody().path("success").asBoolean()).isFalse();
        assertThat(response.getBody().path("message").asText()).isEqualTo("需要登录");
    }

    @Test void authenticatedUserReceives403WithoutLosingTheirSession() {
        String email = "security-http-" + UUID.randomUUID() + "@example.invalid";
        String password = "SecurityHttpTest123!";
        try {
            assertThat(http.postForEntity("/api/auth/register", Map.of("identity", email, "password", password), JsonNode.class)
                    .getStatusCode()).isEqualTo(HttpStatus.OK);
            var login = http.postForObject("/api/auth/login", Map.of("identity", email, "password", password, "role", "USER"), JsonNode.class);
            var headers = new HttpHeaders();
            headers.setBearerAuth(login.path("data").path("accessToken").asText());
            var request = new HttpEntity<Void>(headers);
            var denied = http.exchange("/api/admin/operations/overview", HttpMethod.GET, request, JsonNode.class);
            assertThat(denied.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(denied.getBody().path("success").asBoolean()).isFalse();
            assertThat(denied.getBody().path("message").asText()).isEqualTo("没有权限");
            assertThat(http.exchange("/api/auth/me", HttpMethod.GET, request, JsonNode.class).getStatusCode())
                    .isEqualTo(HttpStatus.OK);
        } finally {
            jdbc.update("DELETE FROM app_user WHERE email=?", email);
        }
    }
}

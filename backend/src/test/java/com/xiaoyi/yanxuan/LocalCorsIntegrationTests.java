package com.xiaoyi.yanxuan;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class LocalCorsIntegrationTests {
    @Autowired MockMvc mvc;

    @Test
    void bothLoopbackAddressesCanReachLoginAndPreflightProfileSaves() throws Exception {
        for (String origin : new String[] { "http://localhost:5173", "http://127.0.0.1:5173" }) {
            // Invalid credentials should reach authentication and return its JSON error, not CORS 403.
            mvc.perform(post("/api/auth/login").header("Origin", origin)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"identity\":\"cors-test@example.com\",\"password\":\"Invalid123!\",\"role\":\"USER\"}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string("Access-Control-Allow-Origin", origin))
                    .andExpect(jsonPath("$.success").value(false));
            mvc.perform(options("/api/profile").header("Origin", origin)
                    .header("Access-Control-Request-Method", "PUT")
                    .header("Access-Control-Request-Headers", "authorization,content-type"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Access-Control-Allow-Origin", origin))
                    .andExpect(header().string("Access-Control-Allow-Methods", containsString("PUT")));
        }
    }

    @Test
    void otherOriginsRemainBlocked() throws Exception {
        for (String origin : new String[] { "https://untrusted.example", "http://localhost:5174", "null" }) {
            mvc.perform(options("/api/profile").header("Origin", origin)
                    .header("Access-Control-Request-Method", "PUT"))
                    .andExpect(status().isForbidden())
                    .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
        }
    }
}

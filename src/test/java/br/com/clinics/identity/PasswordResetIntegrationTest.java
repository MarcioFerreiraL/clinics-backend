package br.com.clinics.identity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HexFormat;

import br.com.clinics.IntegrationTest;
import br.com.clinics.TestUsers;
import br.com.clinics.TestUsers.TestUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class PasswordResetIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;

    private static String sha256(String value) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    }

    private void insertToken(TestUser user, String code, Instant expiresAt) throws Exception {
        jdbc.update("INSERT INTO password_reset_tokens (user_id, token_hash, expires_at) VALUES (?, ?, ?)",
                user.id(), sha256(code), Timestamp.from(expiresAt));
    }

    private void reset(String code, String password, int expected) throws Exception {
        mvc.perform(post("/api/v1/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.createObjectNode().put("code", code).put("new_password", password).toString()))
                .andExpect(status().is(expected));
    }

    @Test
    void forgotPasswordCreatesTokenForKnownPhoneAndHidesUnknownOnes() throws Exception {
        TestUser user = TestUsers.register(mvc, mapper);

        mvc.perform(post("/api/v1/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.createObjectNode().put("phone", user.phone()).toString()))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/v1/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.createObjectNode().put("phone", "(81) 91111-0000").toString()))
                .andExpect(status().isNoContent());

        Integer count = jdbc.queryForObject("SELECT count(*) FROM password_reset_tokens WHERE user_id = ?",
                Integer.class, user.id());
        assertThat(count).isEqualTo(1);
    }

    @Test
    void resetsPasswordOnceAndNewPasswordLogsIn() throws Exception {
        TestUser user = TestUsers.register(mvc, mapper);
        insertToken(user, "123456", Instant.now().plusSeconds(600));

        reset("123456", "NovaSenha99", 204);
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.createObjectNode().put("phone", user.phone()).put("password", "NovaSenha99").toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").exists());
        reset("123456", "OutraSenha99", 400);
    }

    @Test
    void rejectsExpiredAndUnknownCodes() throws Exception {
        TestUser user = TestUsers.register(mvc, mapper);
        insertToken(user, "654321", Instant.now().minusSeconds(60));

        reset("654321", "NovaSenha99", 400);
        reset("000000", "NovaSenha99", 400);
    }
}

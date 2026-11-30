package br.com.clinics.identity;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class AccountDataIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;

    @Test
    void exportsOwnDataWithConsent() throws Exception {
        TestUser user = TestUsers.register(mvc, mapper);

        mvc.perform(get("/api/v1/me/data").header("Authorization", user.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.id").value(user.id().toString()))
                .andExpect(jsonPath("$.consents[0].type").value("TERMS_AND_PRIVACY"))
                .andExpect(jsonPath("$.profile.password_hash").doesNotExist());
        mvc.perform(get("/api/v1/me/data")).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM data_requests WHERE user_id = ? AND type = 'EXPORT'",
                Integer.class, user.id())).isEqualTo(1);
    }

    @Test
    void deletesAccountOnlyWithCorrectPassword() throws Exception {
        TestUser user = TestUsers.register(mvc, mapper);

        mvc.perform(delete("/api/v1/me").header("Authorization", user.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"Errada123\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/v1/me").header("Authorization", user.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"" + TestUsers.PASSWORD + "\"}"))
                .andExpect(status().isNoContent());

        Integer users = jdbc.queryForObject("SELECT count(*) FROM users WHERE id = ?", Integer.class, user.id());
        Integer consents = jdbc.queryForObject("SELECT count(*) FROM consents WHERE user_id = ?", Integer.class, user.id());
        assertThat(users).isZero();
        // O pedido de exclusão fica registrado, sem apontar para a conta apagada.
        assertThat(jdbc.queryForObject("SELECT count(*) FROM data_requests WHERE user_id IS NULL AND type = 'DELETE'",
                Integer.class)).isGreaterThanOrEqualTo(1);
        assertThat(consents).isZero();
    }
}

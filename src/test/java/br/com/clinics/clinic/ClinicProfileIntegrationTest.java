package br.com.clinics.clinic;

import java.util.UUID;

import br.com.clinics.IntegrationTest;
import br.com.clinics.TestUsers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** O gestor lê e edita os dados da própria clínica (GET/PUT /clinic/me), conforme a permissão do cargo. */
@IntegrationTest
@DisplayName("Gestor · edição dos dados da clínica")
class ClinicProfileIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper mapper;

    private UUID userId;
    private UUID clinicId;
    private String originalName;
    private String originalAddress;
    private String originalWhatsapp;

    @AfterEach
    void cleanUp() {
        if (clinicId != null) {
            jdbc.update("UPDATE clinics SET name = ?, address = ?, whatsapp_number = ?, description = NULL WHERE id = ?",
                    originalName, originalAddress, originalWhatsapp, clinicId);
        }
        if (userId != null) {
            jdbc.update("DELETE FROM users WHERE id = ?", userId);
        }
    }

    private String staffToken(String position) throws Exception {
        TestUsers.TestUser user = TestUsers.register(mvc, mapper);
        userId = user.id();
        clinicId = jdbc.queryForObject("SELECT id FROM clinics WHERE id NOT IN (SELECT clinic_id FROM internal_users WHERE clinic_id IS NOT NULL) LIMIT 1", UUID.class);
        originalName = jdbc.queryForObject("SELECT name FROM clinics WHERE id = ?", String.class, clinicId);
        originalAddress = jdbc.queryForObject("SELECT address FROM clinics WHERE id = ?", String.class, clinicId);
        originalWhatsapp = jdbc.queryForObject("SELECT whatsapp_number FROM clinics WHERE id = ?", String.class, clinicId);
        jdbc.update("UPDATE users SET role = 'CLINIC_MANAGER' WHERE id = ?", userId);
        jdbc.update("INSERT INTO internal_users (user_id, position_id, clinic_id) VALUES (?, (SELECT id FROM positions WHERE name = ?), ?)",
                userId, position, clinicId);
        String json = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"%s\",\"password\":\"%s\"}".formatted(user.phone(), TestUsers.PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + mapper.readTree(json).get("token").asString();
    }

    private static final String PAYLOAD = """
            {"name":"  Clínica Renomeada ","description":"Atendimento de segunda a sábado","address":"Rua Nova, 99",
             "neighborhood":"Centro","phone_number":"","whatsapp_number":"(81) 98888-7777"}""";

    @Test
    @DisplayName("gestor lê e edita os dados da própria clínica")
    void managerEditsOwnClinic() throws Exception {
        String token = staffToken("Gestor da clínica");
        mvc.perform(get("/api/v1/clinic/me").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(clinicId.toString()));

        mvc.perform(put("/api/v1/clinic/me").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(PAYLOAD))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Clínica Renomeada"))
                .andExpect(jsonPath("$.whatsapp_number").value("5581988887777"))
                .andExpect(jsonPath("$.phone_number").doesNotExist());

        mvc.perform(get("/api/v1/clinics/" + clinicId)).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Clínica Renomeada"))
                .andExpect(jsonPath("$.address").value("Rua Nova, 99"));
    }

    @Test
    @DisplayName("atendente lê mas não edita (403) e dados inválidos são 400")
    void attendantCannotEditAndValidation() throws Exception {
        String attendant = staffToken("Atendente");
        mvc.perform(get("/api/v1/clinic/me").header("Authorization", attendant)).andExpect(status().isOk());
        mvc.perform(put("/api/v1/clinic/me").header("Authorization", attendant)
                        .contentType(MediaType.APPLICATION_JSON).content(PAYLOAD))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        assertThat(jdbc.queryForObject("SELECT name FROM clinics WHERE id = ?", String.class, clinicId)).isEqualTo(originalName);

        jdbc.update("UPDATE internal_users SET position_id = (SELECT id FROM positions WHERE name = 'Gestor da clínica') WHERE user_id = ?", userId);
        mvc.perform(put("/api/v1/clinic/me").header("Authorization", attendant)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"address\":\"Rua\",\"whatsapp_number\":\"(81) 98888-7777\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/clinic/me").header("Authorization", attendant)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"address\":\"Rua\",\"whatsapp_number\":\"123\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_PHONE"));
    }
}

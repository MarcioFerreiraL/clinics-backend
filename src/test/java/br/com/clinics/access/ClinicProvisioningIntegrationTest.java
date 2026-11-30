package br.com.clinics.access;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import br.com.clinics.IntegrationTest;
import br.com.clinics.TestUsers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Cadastro de clínica com a conta do gestor feito por um administrador (POST /admin/clinics). */
@IntegrationTest
@DisplayName("Admin · cadastro de clínica e gestor")
class ClinicProvisioningIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper mapper;

    private final List<UUID> users = new ArrayList<>();
    private final List<UUID> clinics = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        for (UUID id : users) {
            jdbc.update("DELETE FROM permission_audit_logs WHERE actor_user_id = ? OR target_user_id = ?", id, id);
            jdbc.update("DELETE FROM users WHERE id = ?", id);
        }
        for (UUID id : clinics) {
            jdbc.update("DELETE FROM clinics WHERE id = ?", id);
        }
    }

    private String adminBearer() throws Exception {
        TestUsers.TestUser user = TestUsers.register(mvc, mapper);
        users.add(user.id());
        jdbc.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", user.id());
        jdbc.update("INSERT INTO internal_users (user_id, position_id, clinic_id) VALUES (?, (SELECT id FROM positions WHERE name = 'Administrador'), NULL)",
                user.id());
        return login(user.phone(), TestUsers.PASSWORD);
    }

    private String login(String phone, String password) throws Exception {
        String json = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"%s\",\"password\":\"%s\"}".formatted(phone, password)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + mapper.readTree(json).get("token").asString();
    }

    private UUID positionId(String name) {
        return jdbc.queryForObject("SELECT id FROM positions WHERE name = ?", UUID.class, name);
    }

    private static String phone() {
        return "(81) 9%04d-%04d".formatted(ThreadLocalRandom.current().nextInt(10000), ThreadLocalRandom.current().nextInt(10000));
    }

    private static String body(String clinicName, String managerPhone, String email, String password, UUID position) {
        return """
                {"clinic":{"name":"%s","address":"Rua Teste, 10","neighborhood":"Centro","whatsapp_number":"(81) 99999-1111"},
                 "manager":{"full_name":"Gestor Teste","phone":"%s","email":"%s","password":"%s","position_id":"%s"}}"""
                .formatted(clinicName, managerPhone, email, password, position);
    }

    @Test
    @DisplayName("admin cadastra clínica e gestor; o gestor entra com o telefone e a senha e vê só a própria clínica")
    void adminCreatesClinicAndManager() throws Exception {
        String admin = adminBearer();
        String managerPhone = phone();
        String json = mvc.perform(post("/api/v1/admin/clinics").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Clínica Nova", managerPhone, TestUsers.randomEmail(), "Provisoria1", positionId("Gestor da clínica"))))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.clinic_id").exists())
                .andExpect(jsonPath("$.manager_id").exists()).andReturn().getResponse().getContentAsString();
        JsonNode created = mapper.readTree(json);
        UUID clinicId = UUID.fromString(created.get("clinic_id").asString());
        UUID managerId = UUID.fromString(created.get("manager_id").asString());
        clinics.add(clinicId);
        users.add(managerId);

        assertThat(jdbc.queryForObject("SELECT role FROM users WHERE id = ?", String.class, managerId)).isEqualTo("CLINIC_MANAGER");
        assertThat(jdbc.queryForObject("SELECT clinic_id FROM internal_users WHERE user_id = ?", UUID.class, managerId)).isEqualTo(clinicId);

        String manager = login(managerPhone, "Provisoria1");
        mvc.perform(get("/api/v1/me/access").header("Authorization", manager))
                .andExpect(status().isOk()).andExpect(jsonPath("$.position").value("Gestor da clínica"))
                .andExpect(jsonPath("$.clinic_id").value(clinicId.toString()));
        mvc.perform(get("/api/v1/admin/accounts").header("Authorization", manager)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/clinics/" + clinicId)).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Clínica Nova"));
    }

    @Test
    @DisplayName("quem não é administrador recebe 403, e sem token 401")
    void onlyAdmins() throws Exception {
        String payload = body("Clínica X", phone(), TestUsers.randomEmail(), "Provisoria1", positionId("Gestor da clínica"));
        mvc.perform(post("/api/v1/admin/clinics").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isUnauthorized());
        TestUsers.TestUser patient = TestUsers.register(mvc, mapper);
        users.add(patient.id());
        mvc.perform(post("/api/v1/admin/clinics").header("Authorization", patient.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("telefone repetido é 409 e nada fica gravado; cargo de administrador e senha fraca são 400")
    void validationsAreAtomic() throws Exception {
        String admin = adminBearer();
        TestUsers.TestUser existing = TestUsers.register(mvc, mapper);
        users.add(existing.id());
        int before = jdbc.queryForObject("SELECT count(*) FROM clinics", Integer.class);

        mvc.perform(post("/api/v1/admin/clinics").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(body("Clínica Duplicada", existing.phone(), TestUsers.randomEmail(), "Provisoria1", positionId("Gestor da clínica"))))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PHONE_ALREADY_REGISTERED"));
        mvc.perform(post("/api/v1/admin/clinics").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(body("Clínica Admin", phone(), TestUsers.randomEmail(), "Provisoria1", positionId("Administrador"))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_POSITION"));
        mvc.perform(post("/api/v1/admin/clinics").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(body("Clínica Fraca", phone(), TestUsers.randomEmail(), "curta", positionId("Atendente"))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("WEAK_PASSWORD"));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM clinics", Integer.class)).isEqualTo(before);
    }
}

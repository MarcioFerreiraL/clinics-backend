package br.com.clinics.engagement;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import br.com.clinics.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class ContactLinkIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper mapper;

    private UUID examId(String clinic, String type) {
        return jdbc.queryForObject("""
                SELECT e.id FROM exams e JOIN clinics c ON c.id = e.clinic_id JOIN exam_types t ON t.id = e.exam_type_id
                WHERE c.name = ? AND t.name = ?""", UUID.class, clinic, type);
    }

    private String registerAndGetToken() throws Exception {
        String phone = "(81) 9%04d-%04d".formatted(ThreadLocalRandom.current().nextInt(10000), ThreadLocalRandom.current().nextInt(10000));
        String json = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(br.com.clinics.TestUsers.registrationJson("Maria", phone, "Senha1234")))
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(json).get("token").asString();
    }

    @Test
    void visitorContactReturnsLinkAndCountsOneClick() throws Exception {
        UUID id = examId("Clínica Santa Mariazinha", "Ultrassom Abdominal Total");
        int before = jdbc.queryForObject("SELECT count(*) FROM contact_events", Integer.class);

        mvc.perform(post("/api/v1/exams/{id}/contacts", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.whatsapp_url").value(org.hamcrest.Matchers.startsWith("https://wa.me/5581999999999?text=")))
                .andExpect(jsonPath("$.whatsapp_url").value(org.hamcrest.Matchers.containsString("Ultrassom%20Abdominal%20Total")))
                .andExpect(jsonPath("$.estimated_savings").doesNotExist())
                .andExpect(jsonPath("$.contact_id").doesNotExist());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM contact_events", Integer.class)).isEqualTo(before + 1);
        var row = jdbc.queryForMap("SELECT user_id, estimated_savings FROM contact_events WHERE exam_id = ? ORDER BY created_at DESC LIMIT 1", id);
        assertThat(row.get("user_id")).isNull();
        assertThat(row.get("estimated_savings")).hasToString("0.00");
    }

    @Test
    void authenticatedContactAlsoReturnsTheLink() throws Exception {
        UUID id = examId("Laboratório São Zezinho", "Hemograma Completo");
        String token = registerAndGetToken();

        mvc.perform(post("/api/v1/exams/{id}/contacts", id).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.whatsapp_url").exists());
    }

    @Test
    void unknownExamIs404() throws Exception {
        mvc.perform(post("/api/v1/exams/{id}/contacts", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("EXAM_NOT_FOUND"));
    }

    @Test
    void invalidTokenIsRejectedEvenOnPublicRoutes() throws Exception {
        mvc.perform(post("/api/v1/exams/{id}/contacts", UUID.randomUUID()).header("Authorization", "Bearer lixo"))
                .andExpect(status().isUnauthorized());
    }

}

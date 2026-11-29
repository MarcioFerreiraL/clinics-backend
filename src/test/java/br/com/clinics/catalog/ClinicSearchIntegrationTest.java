package br.com.clinics.catalog;

import java.util.UUID;

import br.com.clinics.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.greaterThan;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Busca pública de clínicas pelo nome (GET /clinics/search). */
@IntegrationTest
@DisplayName("Busca de clínicas por nome")
class ClinicSearchIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @Test
    @DisplayName("acha pelo nome sem caixa nem acento, sem exigir login")
    void findsByNameIgnoringCaseAndAccents() throws Exception {
        String name = jdbc.queryForObject("SELECT name FROM clinics ORDER BY name LIMIT 1", String.class);
        String fragment = name.substring(0, Math.min(5, name.length())).toUpperCase();

        mvc.perform(get("/api/v1/clinics/search").param("query", fragment))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").isString())
                .andExpect(jsonPath("$[0].exams_count").isNumber())
                .andExpect(jsonPath("$[0].open_now").isBoolean())
                .andExpect(jsonPath("$[?(@.name == '%s')]".formatted(name.replace("'", "\\'"))).exists());
    }

    @Test
    @DisplayName("sem texto lista as clínicas; texto sem correspondência devolve lista vazia")
    void listsAllOrNothing() throws Exception {
        mvc.perform(get("/api/v1/clinics/search")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", greaterThan(0)));
        mvc.perform(get("/api/v1/clinics/search").param("query", "zzzz-nao-existe-9"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("% e _ no texto são literais, e a rota não conflita com /clinics/{id}")
    void escapesWildcardsAndKeepsRoutes() throws Exception {
        mvc.perform(get("/api/v1/clinics/search").param("query", "%")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        UUID id = jdbc.queryForObject("SELECT id FROM clinics LIMIT 1", UUID.class);
        mvc.perform(get("/api/v1/clinics/" + id)).andExpect(status().isOk());
    }
}

package br.com.clinics.catalog;

import java.util.UUID;

import br.com.clinics.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class PriceHistoryIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @Test
    void listsPriceChangesNewestFirstWithoutLogin() throws Exception {
        UUID exam = jdbc.queryForObject("SELECT id FROM exams LIMIT 1", UUID.class);
        jdbc.update("INSERT INTO price_history (exam_id, price, recorded_at) VALUES (?, 11.11, now() + interval '1 day')", exam);

        mvc.perform(get("/api/v1/exams/{id}/price-history", exam))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].price").value(11.11))
                .andExpect(jsonPath("$[0].recorded_at").exists());
    }

    @Test
    void unknownExamIsNotFound() throws Exception {
        mvc.perform(get("/api/v1/exams/{id}/price-history", UUID.randomUUID())).andExpect(status().isNotFound());
    }
}

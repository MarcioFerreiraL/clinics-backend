package br.com.clinics.catalog;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.UUID;

import br.com.clinics.catalog.CatalogService.Offer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Regras do catálogo que dependem de limites exatos, difíceis de cobrir só pela API. */
class CatalogRulesTest {

    private static final ZoneId RECIFE = ZoneId.of("America/Recife");

    private static Offer offer(String price, String average) {
        return new Offer(UUID.randomUUID(), UUID.randomUUID(), "Hemograma", Category.SANGUE, null, UUID.randomUUID(),
                "Clínica", "Centro", BigDecimal.ZERO, false, "5581999999999", null, new BigDecimal(price),
                null, null, new BigDecimal(average));
    }

    @Test
    @DisplayName("RN22: abre inclusive e fecha exclusive, só no dia da semana do horário")
    void openNow() {
        OperatingHours hours = new OperatingHours(1, LocalTime.of(7, 0), LocalTime.of(17, 0));
        ZonedDateTime monday = ZonedDateTime.of(2026, 10, 26, 0, 0, 0, 0, RECIFE);
        assertThat(hours.covers(monday.withHour(6).withMinute(59))).isFalse();
        assertThat(hours.covers(monday.withHour(7))).isTrue();
        assertThat(hours.covers(monday.withHour(16).withMinute(59))).isTrue();
        assertThat(hours.covers(monday.withHour(17))).isFalse();
        assertThat(hours.covers(monday.plusDays(1).withHour(10))).isFalse();
    }
}

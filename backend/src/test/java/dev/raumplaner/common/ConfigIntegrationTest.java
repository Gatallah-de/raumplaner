package dev.raumplaner.common;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.raumplaner.support.IntegrationTest;
import org.junit.jupiter.api.Test;

class ConfigIntegrationTest extends IntegrationTest {

    @Test
    void exposesTheBookingSettingsWithoutLogin() throws Exception {
        mvc.perform(get("/api/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.timeZone").value("Europe/Berlin"))
                .andExpect(jsonPath("$.opensAt").value("07:00:00"))
                .andExpect(jsonPath("$.closesAt").value("22:00:00"))
                .andExpect(jsonPath("$.slotMinutes").value(15))
                .andExpect(jsonPath("$.maxDurationMinutes").value(240))
                .andExpect(jsonPath("$.weeklyLimits.student").value(5))
                .andExpect(jsonPath("$.weeklyLimits.staff").value(20));
    }
}

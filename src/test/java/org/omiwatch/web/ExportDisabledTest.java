package org.omiwatch.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.omiwatch.config.ExportProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/** Export is off when EXPORT_TOKEN is empty or too short: every request is 404. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:sqlite:target/test-export-off-${random.uuid}.db",
        "omiwatch.export.token=short"
})
@AutoConfigureMockMvc
class ExportDisabledTest {

    @Autowired MockMvc mvc;

    @Test
    void shortTokenDisablesExport() throws Exception {
        mvc.perform(get("/export/summary.csv").param("token", "short")).andExpect(status().isNotFound());
        mvc.perform(get("/export/summary.csv").param("token", "")).andExpect(status().isNotFound());
    }

    @Test
    void emptyTokenNeverMatches() {
        assertThat(new ExportProperties("").matches("")).isFalse();
        assertThat(new ExportProperties(null).matches(null)).isFalse();
        assertThat(new ExportProperties("0123456789abcdef").toString())
                .doesNotContain("0123456789abcdef");
    }
}

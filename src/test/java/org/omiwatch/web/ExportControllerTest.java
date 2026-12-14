package org.omiwatch.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.omiwatch.domain.Alert;
import org.omiwatch.domain.AlertStatus;
import org.omiwatch.domain.Language;
import org.omiwatch.domain.Level;
import org.omiwatch.domain.Person;
import org.omiwatch.domain.Report;
import org.omiwatch.domain.Role;
import org.omiwatch.domain.SignupStep;
import org.omiwatch.domain.Warning;
import org.omiwatch.domain.WarningSource;
import org.omiwatch.repo.AlertRepository;
import org.omiwatch.repo.PersonRepository;
import org.omiwatch.repo.ReportRepository;
import org.omiwatch.repo.WarningRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/** Slice 9 tests: token check, every table, masking, formula safety, summary counts. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:sqlite:target/test-export-${random.uuid}.db",
        "omiwatch.export.token=" + ExportControllerTest.TOKEN,
        "omiwatch.zones.ids=A,B"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ExportControllerTest {

    static final String TOKEN = "test-export-token-0123456789";

    @Autowired MockMvc mvc;
    @Autowired PersonRepository people;
    @Autowired ReportRepository reports;
    @Autowired WarningRepository warnings;
    @Autowired AlertRepository alerts;

    /** Two signed-up people in A (one reporter, YO), one half-signed-up in B, data in every table. */
    @BeforeAll
    void seed() {
        people.saveAndFlush(person("whatsapp:+2348011112222", "A", Language.EN, Role.REPORTER, SignupStep.DONE));
        people.saveAndFlush(person("whatsapp:+2348033334444", "A", Language.YO, Role.RESIDENT, SignupStep.DONE));
        people.saveAndFlush(person("whatsapp:+2348055556666", "B", null, Role.RESIDENT, SignupStep.LANGUAGE));
        reports.saveAndFlush(new Report("whatsapp:+2348011112222", "A", Level.KNEE, "https://api.twilio.com/x"));
        warnings.saveAndFlush(new Warning("A", WarningSource.NIMET, "=HYPERLINK(\"http://evil\") \"rain\", heavy",
                Instant.now().plusSeconds(3600)));
        Alert sent = new Alert("A", "2 reporters in 30 min");
        sent.setStatus(AlertStatus.SENT);
        sent.setRecipients(2);
        sent.setApprovedBy("whatsapp:+2340000000001");
        alerts.saveAndFlush(sent);
        alerts.saveAndFlush(new Alert("B", "1 report + NIMET warning"));
    }

    @Test
    void wrongOrMissingTokenIs404() throws Exception {
        mvc.perform(get("/export/people.csv")).andExpect(status().isNotFound());
        mvc.perform(get("/export/people.csv").param("token", "wrong-token-0123456789")).andExpect(status().isNotFound());
        mvc.perform(get("/export/people.csv").param("token", TOKEN.substring(0, TOKEN.length() - 1)))
                .andExpect(status().isNotFound());
    }

    @Test
    void unknownTableIs404() throws Exception {
        mvc.perform(get("/export/inbound_message.csv").param("token", TOKEN)).andExpect(status().isNotFound());
        mvc.perform(get("/export/..%2Fetc.csv").param("token", TOKEN)).andExpect(status().isNotFound());
    }

    @Test
    void peopleAreMaskedAndDownloadable() throws Exception {
        mvc.perform(get("/export/people.csv").param("token", TOKEN))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("omiwatch-people.csv")))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(content().string(containsString("\"id\",\"phone\",\"role\"")))
                .andExpect(content().string(containsString("\"234******2222\"")))
                .andExpect(content().string(not(containsString("8011112222"))));
    }

    @Test
    void reportsShowPhotoFlagNotUrl() throws Exception {
        mvc.perform(get("/export/reports.csv").param("token", TOKEN))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"KNEE\",\"true\"")))
                .andExpect(content().string(not(containsString("api.twilio.com"))));
    }

    /** Coordinator-typed text with a formula, quotes and a comma is neutralised and escaped. */
    @Test
    void warningsAreFormulaSafe() throws Exception {
        mvc.perform(get("/export/warnings.csv").param("token", TOKEN))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"'=HYPERLINK(\"\"http://evil\"\") \"\"rain\"\", heavy\"")));
    }

    @Test
    void alertsMaskTheDecider() throws Exception {
        mvc.perform(get("/export/alerts.csv").param("token", TOKEN))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"SENT\",\"234******0001\"")))
                .andExpect(content().string(not(containsString("2340000000001"))));
    }

    /** A wrong token looks exactly like an unknown URL (same status and content type). */
    @Test
    void failureLooksLikeUnknownUrl() throws Exception {
        String unknown = mvc.perform(get("/no-such-page")).andReturn().getResponse().getContentType();
        String denied = mvc.perform(get("/export/people.csv").param("token", "wrong-token-0123456789"))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentType();
        assertThat(denied).isEqualTo(unknown);
        mvc.perform(get("/export/People.csv").param("token", TOKEN)).andExpect(status().isNotFound());
    }

    @Test
    void nosniffHeader() throws Exception {
        mvc.perform(get("/export/summary.csv").param("token", TOKEN))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void summaryCounts() throws Exception {
        mvc.perform(get("/export/summary.csv").param("token", TOKEN))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"people_signed_up\",\"all\",\"2\"")))
                .andExpect(content().string(containsString("\"people_signed_up_by_zone\",\"A\",\"2\"")))
                .andExpect(content().string(containsString("\"people_signed_up_by_language\",\"YO\",\"1\"")))
                .andExpect(content().string(containsString("\"reporters\",\"all\",\"1\"")))
                .andExpect(content().string(containsString("\"reports\",\"all\",\"1\"")))
                .andExpect(content().string(containsString("\"alerts_by_status\",\"PENDING\",\"1\"")))
                .andExpect(content().string(containsString("\"alert_messages_delivered\",\"all\",\"2\"")));
    }

    private static Person person(String phone, String zone, Language lang, Role role, SignupStep step) {
        Person p = new Person(phone);
        p.setZone(zone);
        p.setLanguage(lang);
        p.setRole(role);
        p.setSignupStep(step);
        return p;
    }
}

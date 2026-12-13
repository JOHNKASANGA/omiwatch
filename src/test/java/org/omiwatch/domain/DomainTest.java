package org.omiwatch.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.omiwatch.config.ZoneProperties;
import org.omiwatch.repo.AlertRepository;
import org.omiwatch.repo.PersonRepository;
import org.omiwatch.repo.ReportRepository;
import org.omiwatch.repo.WarningRepository;
import org.omiwatch.service.MessageLog;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Slice 3 tests: every table saves and loads against a fresh SQLite file,
 * phones are unique, MessageSids are processed once, zones are checked.
 */
@SpringBootTest(properties = "omiwatch.zones.ids=A,B")
class DomainTest {

    private static final Path DB = Path.of("target", "test-domain-" + UUID.randomUUID() + ".db");

    /** Fresh database file per run. */
    @DynamicPropertySource
    static void dbUrl(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + DB);
    }

    @Autowired PersonRepository people;
    @Autowired ReportRepository reports;
    @Autowired WarningRepository warnings;
    @Autowired AlertRepository alerts;
    @Autowired MessageLog messageLog;
    @Autowired ZoneProperties zones;

    /** Happy path: a person round-trips with enums and timestamps intact. */
    @Test
    void personSavesAndLoads() {
        Person p = new Person("whatsapp:+2348000000001");
        p.setLanguage(Language.YO);
        p.setZone("A");
        p.setConsentAt(Instant.now().truncatedTo(ChronoUnit.MILLIS));
        people.saveAndFlush(p);

        Person loaded = people.findByPhone("whatsapp:+2348000000001").orElseThrow();
        assertThat(loaded.getRole()).isEqualTo(Role.RESIDENT);
        assertThat(loaded.getSignupStep()).isEqualTo(SignupStep.LANGUAGE);
        assertThat(loaded.getLanguage()).isEqualTo(Language.YO);
        assertThat(loaded.getConsentAt()).isEqualTo(p.getConsentAt());
    }

    /** Happy path: report, warning and alert rows save with their fields. */
    @Test
    void otherTablesSaveAndLoad() {
        Report r = reports.saveAndFlush(new Report("whatsapp:+2348000000002", "A", Level.KNEE, null));
        Warning w = warnings.saveAndFlush(new Warning("A", WarningSource.NIMET, "Heavy rain", Instant.now().plusSeconds(3600)));
        Alert a = alerts.saveAndFlush(new Alert("A", "2 reports in 30 min"));

        assertThat(reports.findById(r.getId()).orElseThrow().getLevel()).isEqualTo(Level.KNEE);
        assertThat(warnings.findById(w.getId()).orElseThrow().getSource()).isEqualTo(WarningSource.NIMET);
        assertThat(alerts.findById(a.getId()).orElseThrow().getStatus()).isEqualTo(AlertStatus.PENDING);
    }

    /** Failure: two rows with the same phone are refused by the database. */
    @Test
    void phoneIsUnique() {
        people.saveAndFlush(new Person("whatsapp:+2348000000003"));
        assertThatThrownBy(() -> people.saveAndFlush(new Person("whatsapp:+2348000000003")))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("UNIQUE constraint failed: person.phone");
    }

    /** Replay protection: the same SID is accepted once only. */
    @Test
    void messageSidProcessedOnce() {
        String sid = "SM" + UUID.randomUUID().toString().replace("-", "");
        assertThat(messageLog.firstTime(sid)).isTrue();
        assertThat(messageLog.firstTime(sid)).isFalse();
    }

    /** Replay race: a SID saved behind MessageLog's back (as a parallel request would) is still a repeat. */
    @Test
    void messageSidRaceIsRepeat(@Autowired org.omiwatch.repo.InboundMessageRepository inbound) {
        String sid = "SM" + UUID.randomUUID().toString().replace("-", "");
        inbound.saveAndFlush(new InboundMessage(sid));
        assertThat(messageLog.firstTime(sid)).isFalse();
    }

    /** Zones: configured ids pass (any case), unknown or blank fail. */
    @Test
    void zonesAreChecked() {
        assertThat(zones.isValid("a")).isTrue();
        assertThat(zones.isValid("Z")).isFalse();
        assertThat(zones.isValid("")).isFalse();
        assertThat(zones.isValid(null)).isFalse();
        assertThat(zones.canonical(" a ")).contains("A");
    }
}

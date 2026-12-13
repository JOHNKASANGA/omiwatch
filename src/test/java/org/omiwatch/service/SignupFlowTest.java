package org.omiwatch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;

import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.omiwatch.domain.Alert;
import org.omiwatch.domain.Language;
import org.omiwatch.domain.Level;
import org.omiwatch.domain.Person;
import org.omiwatch.domain.Report;
import org.omiwatch.domain.SignupStep;
import org.omiwatch.repo.AlertRepository;
import org.omiwatch.repo.InboundMessageRepository;
import org.omiwatch.repo.PersonRepository;
import org.omiwatch.repo.ReportRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * Slice 4 tests: the signup conversation through MessageRouter, STOP deletion,
 * and rollback of the MessageSid record when processing fails.
 */
@SpringBootTest(properties = "omiwatch.zones.ids=A,B")
class SignupFlowTest {

    private static final Path DB = Path.of("target", "test-signup-" + UUID.randomUUID() + ".db");

    /** Fresh database file per run. */
    @DynamicPropertySource
    static void dbUrl(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + DB);
    }

    @Autowired MessageRouter router;
    @Autowired PersonRepository people;
    @Autowired ReportRepository reports;
    @Autowired InboundMessageRepository inbound;
    @Autowired AlertRepository alerts;
    @MockitoSpyBean SignupHandler signup;

    /** Happy path: YES -> 2 -> a -> signed up in Yorùbá for zone A. */
    @Test
    void fullSignupInThreeReplies() {
        String phone = phone();
        assertThat(send(phone, "Hi")).contains("Reply YES");
        assertThat(people.findByPhone(phone)).isEmpty(); // nothing stored before consent

        assertThat(send(phone, "yes")).contains("Choose your language");
        assertThat(send(phone, "2")).contains("Agbègbè wo");
        assertThat(send(phone, " a ")).contains("agbègbè A");

        Person p = people.findByPhone(phone).orElseThrow();
        assertThat(p.getConsentAt()).isNotNull();
        assertThat(p.getLanguage()).isEqualTo(Language.YO);
        assertThat(p.getZone()).isEqualTo("A");
        assertThat(p.getSignupStep()).isEqualTo(SignupStep.DONE);
    }

    /** Edge case: bad language and unknown zone repeat the question without moving on. */
    @Test
    void wrongAnswersRepeatTheQuestion() {
        String phone = phone();
        send(phone, "YES");
        assertThat(send(phone, "9")).contains("Choose your language");
        send(phone, "1");
        assertThat(send(phone, "Z")).contains("not on the list").contains("A, B");
        assertThat(people.findByPhone(phone).orElseThrow().getSignupStep()).isEqualTo(SignupStep.ZONE);
    }

    /** STOP deletes the person and their reports, clears them from alerts, leaves others alone. */
    @Test
    void stopDeletesEverything() {
        String phone = phone();
        String other = phone();
        send(phone, "YES");
        reports.saveAndFlush(new Report(phone, "A", Level.KNEE, null));
        Report otherReport = reports.saveAndFlush(new Report(other, "A", Level.ANKLE, null));
        Alert alert = new Alert("A", "test");
        alert.setApprovedBy(phone);
        alert = alerts.saveAndFlush(alert);

        assertThat(send(phone, "Stop.")).contains("deleted");
        assertThat(people.findByPhone(phone)).isEmpty();
        assertThat(reports.findAll()).noneMatch(r -> r.getReporterPhone().equals(phone));
        assertThat(reports.findById(otherReport.getId())).isPresent();
        Alert kept = alerts.findById(alert.getId()).orElseThrow();
        assertThat(kept.getApprovedBy()).isNull();
    }

    /** STOP from a number that never signed up: confirms and stores nothing. */
    @Test
    void stopFromUnknownStoresNothing() {
        String phone = phone();
        assertThat(send(phone, "STOP")).contains("deleted");
        assertThat(people.findByPhone(phone)).isEmpty();
    }

    /** A signed-up person gets the status reply and never re-enters signup. */
    @Test
    void signedUpPersonGetsStatus() {
        String phone = phone();
        send(phone, "y");
        send(phone, "pidgin");
        send(phone, "B");
        assertThat(send(phone, "1")).contains("You don join flood alert for zone B");
        assertThat(people.findByPhone(phone).orElseThrow().getLanguage()).isEqualTo(Language.PCM);
    }

    /** Failure after a row was saved: both the person change and the SID roll back. */
    @Test
    void failureMidSignupRollsBackPersonChange() {
        String phone = phone();
        send(phone, "YES");
        String sid = sid();
        doThrow(new RuntimeException("boom")).when(signup).handleStep(org.mockito.ArgumentMatchers.any(), anyString());
        assertThatThrownBy(() -> router.handle(phone, "2", sid, null)).hasMessage("boom");
        doCallRealMethod().when(signup).handleStep(org.mockito.ArgumentMatchers.any(), anyString());
        assertThat(inbound.existsById(sid)).isFalse();
        assertThat(people.findByPhone(phone).orElseThrow().getLanguage()).isNull();
    }

    /** Failure: processing throws -> SID record rolled back -> Twilio retry is processed. */
    @Test
    void failedProcessingDoesNotSwallowRetry() {
        String phone = phone();
        String sid = sid();
        doThrow(new RuntimeException("boom")).when(signup).handleNew(anyString(), anyString());
        assertThatThrownBy(() -> router.handle(phone, "YES", sid, null)).hasMessage("boom");
        assertThat(inbound.existsById(sid)).isFalse();

        doCallRealMethod().when(signup).handleNew(anyString(), anyString());
        assertThat(router.handle(phone, "YES", sid, null)).hasValueSatisfying(r -> assertThat(r).contains("Choose your language"));
        assertThat(inbound.existsById(sid)).isTrue();
    }

    private String send(String phone, String body) {
        return router.handle(phone, body, sid(), null).orElseThrow();
    }

    private static String sid() {
        return "SM" + UUID.randomUUID().toString().replace("-", "");
    }

    private static String phone() {
        return "whatsapp:+234" + (1_000_000_000L + (long) (Math.random() * 8_999_999_999L));
    }
}

package org.omiwatch.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.omiwatch.domain.Language;
import org.omiwatch.domain.Level;
import org.omiwatch.domain.Person;
import org.omiwatch.domain.Report;
import org.omiwatch.domain.Role;
import org.omiwatch.domain.SignupStep;
import org.omiwatch.repo.PersonRepository;
import org.omiwatch.repo.ReportRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Slice 5 tests: reporters save reports through MessageRouter; others cannot. */
@SpringBootTest(properties = "omiwatch.zones.ids=A,B")
class ReportFlowTest {

    private static final Path DB = Path.of("target", "test-report-" + UUID.randomUUID() + ".db");

    /** Fresh database file per run. */
    @DynamicPropertySource
    static void dbUrl(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + DB);
    }

    @Autowired MessageRouter router;
    @Autowired PersonRepository people;
    @Autowired ReportRepository reports;

    /** Happy path: "A KNEE" saves a report and confirms. */
    @Test
    void validReportIsSaved() {
        String phone = signedUp(Role.REPORTER);
        assertThat(send(phone, "A KNEE", null)).contains("Report received for zone A").contains("KNEE");
        assertThat(reportsFrom(phone)).singleElement()
                .satisfies(r -> {
                    assertThat(r.getZone()).isEqualTo("A");
                    assertThat(r.getLevel()).isEqualTo(Level.KNEE);
                    assertThat(r.getPhotoUrl()).isNull();
                });
    }

    /** Either order, lower case and number shortcuts work. */
    @Test
    void orderAndShortcutsWork() {
        String phone = signedUp(Role.REPORTER);
        send(phone, "3 b", null);
        assertThat(reportsFrom(phone)).singleElement()
                .satisfies(r -> assertThat(r.getLevel()).isEqualTo(Level.WAIST))
                .satisfies(r -> assertThat(r.getZone()).isEqualTo("B"));
    }

    /** A Twilio-hosted photo link is stored. */
    @Test
    void twilioPhotoIsStored() {
        String phone = signedUp(Role.REPORTER);
        String url = "https://api.twilio.com/2010-04-01/Accounts/AC1/Messages/MM1/Media/ME1";
        send(phone, "A ANKLE", url);
        assertThat(reportsFrom(phone)).singleElement().satisfies(r -> assertThat(r.getPhotoUrl()).isEqualTo(url));
    }

    /** A link from anywhere else is dropped; the report still saves. */
    @Test
    void foreignLinkIsDropped() {
        String phone = signedUp(Role.REPORTER);
        send(phone, "A ANKLE", "https://evil.example/x.jpg");
        assertThat(reportsFrom(phone)).singleElement().satisfies(r -> assertThat(r.getPhotoUrl()).isNull());
    }

    /** Failure: bad zone, bad level or extra words -> format guide, nothing saved. */
    @Test
    void badReportsGetGuide() {
        String phone = signedUp(Role.REPORTER);
        assertThat(send(phone, "Z KNEE", null)).contains("To report").contains("A, B");
        assertThat(send(phone, "A NECK", null)).contains("To report");
        assertThat(send(phone, "A KNEE now", null)).contains("To report");
        assertThat(send(phone, "A", null)).contains("To report");
        assertThat(send(phone, "A B", null)).contains("To report");
        assertThat(send(phone, "1 2", null)).contains("To report");
        assertThat(send(phone, "", "https://api.twilio.com/x")).contains("To report"); // photo, no caption
        assertThat(reportsFrom(phone)).isEmpty();
    }

    /** Lookalike hosts, overlong and odd-character links are dropped. */
    @Test
    void unsafeLinksAreDropped() {
        assertThat(ReportHandler.safeMedia("https://api.twilio.com.evil.example/x")).isNull();
        assertThat(ReportHandler.safeMedia("https://api.twilio.com@evil.example/x")).isNull();
        assertThat(ReportHandler.safeMedia("https://api.twilio.com/" + "a".repeat(600))).isNull();
        assertThat(ReportHandler.safeMedia("https://api.twilio.com/a b")).isNull();
        assertThat(ReportHandler.safeMedia("https://api.twilio.com/ok")).isEqualTo("https://api.twilio.com/ok");
        String prefix = ReportHandler.TWILIO_MEDIA_PREFIX;
        assertThat(ReportHandler.safeMedia(prefix + "a".repeat(512 - prefix.length()))).isNotNull(); // exactly 512
        assertThat(ReportHandler.safeMedia(prefix + "a".repeat(513 - prefix.length()))).isNull();    // 513
        assertThat(ReportHandler.safeMedia("https://api.twilio.com/caf\u00e9")).isNull();
        assertThat(ReportHandler.safeMedia("https://api.twilio.com/a\nb")).isNull();
        assertThat(ReportHandler.safeMedia("https://api.twilio.com/a\tb")).isNull();
        assertThat(ReportHandler.safeMedia("http://api.twilio.com/x")).isNull();
        assertThat(ReportHandler.safeMedia("HTTPS://API.TWILIO.COM/x")).isNull();
        assertThat(ReportHandler.safeMedia(null)).isNull();
    }

    /** A reporter can still leave with STOP; their reports are deleted. */
    @Test
    void reporterCanStop() {
        String phone = signedUp(Role.REPORTER);
        send(phone, "A KNEE", null);
        assertThat(send(phone, "STOP", null)).contains("deleted");
        assertThat(reportsFrom(phone)).isEmpty();
        assertThat(people.findByPhone(phone)).isEmpty();
    }

    /** A resident sending a report-shaped message saves nothing. */
    @Test
    void residentCannotReport() {
        String phone = signedUp(Role.RESIDENT);
        assertThat(send(phone, "A KNEE", null)).contains("signed up");
        assertThat(reportsFrom(phone)).isEmpty();
    }

    /** Reply comes in the reporter's language. */
    @Test
    void replyInReporterLanguage() {
        Person p = new Person(phone());
        p.setRole(Role.REPORTER);
        p.setLanguage(Language.PCM);
        p.setZone("A");
        p.setSignupStep(SignupStep.DONE);
        people.saveAndFlush(p);
        assertThat(send(p.getPhone(), "A KNEE", null)).contains("We don collect your report");
    }

    private String signedUp(Role role) {
        Person p = new Person(phone());
        p.setRole(role);
        p.setLanguage(Language.EN);
        p.setZone("A");
        p.setSignupStep(SignupStep.DONE);
        return people.saveAndFlush(p).getPhone();
    }

    private java.util.List<Report> reportsFrom(String phone) {
        return reports.findAll().stream().filter(r -> r.getReporterPhone().equals(phone)).toList();
    }

    private String send(String phone, String body, String media) {
        return router.handle(phone, body, "SM" + UUID.randomUUID().toString().replace("-", ""), media).orElseThrow();
    }

    private static String phone() {
        return "whatsapp:+234" + (1_000_000_000L + (long) (Math.random() * 8_999_999_999L));
    }
}

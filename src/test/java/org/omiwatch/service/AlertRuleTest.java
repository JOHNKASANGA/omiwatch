package org.omiwatch.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Slice 6 tests. Each test uses its own zone id (fresh UUID) and explicit times,
 * so tests never see each other's reports or alerts.
 */
@SpringBootTest
class AlertRuleTest {

    private static final Path DB = Path.of("target", "test-rule-" + UUID.randomUUID() + ".db");
    private static final Instant T0 = Instant.parse("2027-05-01T10:00:00Z");

    /** Fresh database file per run; zones A,B for the end-to-end test. */
    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + DB);
        registry.add("omiwatch.zones.ids", () -> "A,B");
    }

    @Autowired AlertRule rule;
    @Autowired ReportRepository reports;
    @Autowired WarningRepository warnings;
    @Autowired AlertRepository alerts;
    @Autowired PersonRepository people;
    @Autowired MessageRouter router;

    @Test
    void oneReportDoesNotAlert() {
        String z = zone();
        report("r1", z, T0);
        assertThat(rule.evaluate(z, T0)).isEmpty();
    }

    @Test
    void sameReporterTwiceDoesNotAlert() {
        String z = zone();
        report("r1", z, T0.minusSeconds(60));
        report("r1", z, T0);
        assertThat(rule.evaluate(z, T0)).isEmpty();
    }

    @Test
    void twoReportersWithin30MinAlertOnce() {
        String z = zone();
        report("r1", z, T0.minus(Duration.ofMinutes(20)));
        report("r2", z, T0);
        assertThat(rule.evaluate(z, T0)).hasValueSatisfying(a -> {
            assertThat(a.getStatus()).isEqualTo(AlertStatus.PENDING);
            assertThat(a.getReason()).isEqualTo("2 reporters in 30 min");
        });
        assertThat(alertsIn(z)).isEqualTo(1);
    }

    @Test
    void reportsMoreThan30MinApartDoNotAlert() {
        String z = zone();
        report("r1", z, T0.minus(Duration.ofMinutes(31)));
        report("r2", z, T0);
        assertThat(rule.evaluate(z, T0)).isEmpty();
    }

    @Test
    void oneReportPlusActiveWarningAlerts() {
        String z = zone();
        warnings.saveAndFlush(new Warning(z, WarningSource.NIMET, "Heavy rain", T0.plus(Duration.ofHours(3))));
        report("r1", z, T0);
        assertThat(rule.evaluate(z, T0)).hasValueSatisfying(a ->
                assertThat(a.getReason()).isEqualTo("1 report + NIMET warning"));
    }

    @Test
    void expiredWarningDoesNotCount() {
        String z = zone();
        warnings.saveAndFlush(new Warning(z, WarningSource.NIMET, "Old", T0.minusSeconds(1)));
        report("r1", z, T0);
        assertThat(rule.evaluate(z, T0)).isEmpty();
    }

    @Test
    void thirdReportWithinCooldownCreatesNothing() {
        String z = zone();
        report("r1", z, T0);
        report("r2", z, T0);
        assertThat(rule.evaluate(z, T0)).isPresent();
        report("r3", z, T0.plus(Duration.ofMinutes(10)));
        assertThat(rule.evaluate(z, T0.plus(Duration.ofMinutes(10)))).isEmpty();
        assertThat(alertsIn(z)).isEqualTo(1);
    }

    @Test
    void rejectedAlertAlsoBlocksForTwoHours() {
        String z = zone();
        Alert rejected = new Alert(z, "earlier", T0.minus(Duration.ofHours(1)));
        rejected.setStatus(AlertStatus.REJECTED);
        alerts.saveAndFlush(rejected);
        report("r1", z, T0);
        report("r2", z, T0);
        assertThat(rule.evaluate(z, T0)).isEmpty();
    }

    @Test
    void sameZoneCanAlertAgainAfterTwoHours() {
        String z = zone();
        alerts.saveAndFlush(new Alert(z, "earlier", T0.minus(Duration.ofHours(2)).minusSeconds(1)));
        report("r1", z, T0);
        report("r2", z, T0);
        assertThat(rule.evaluate(z, T0)).isPresent();
    }

    /** Boundary: a report exactly 30 min old is outside the window. */
    @Test
    void reportExactly30MinOldIsNotCounted() {
        String z = zone();
        report("r1", z, T0.minus(Duration.ofMinutes(30)));
        report("r2", z, T0);
        assertThat(rule.evaluate(z, T0)).isEmpty();
    }

    /** Boundary: an alert exactly 2 h old no longer blocks. */
    @Test
    void alertExactlyTwoHoursOldDoesNotBlock() {
        String z = zone();
        alerts.saveAndFlush(new Alert(z, "earlier", T0.minus(Duration.ofHours(2))));
        report("r1", z, T0);
        report("r2", z, T0);
        assertThat(rule.evaluate(z, T0)).isPresent();
    }

    /** Boundary: a warning whose validUntil equals now is no longer active. */
    @Test
    void warningEndingNowIsInactive() {
        String z = zone();
        warnings.saveAndFlush(new Warning(z, WarningSource.NIHSA, "Ends now", T0));
        report("r1", z, T0);
        assertThat(rule.evaluate(z, T0)).isEmpty();
    }

    /** A warning for another zone does not help this zone fire. */
    @Test
    void warningInOtherZoneDoesNotCount() {
        String z = zone();
        warnings.saveAndFlush(new Warning(zone(), WarningSource.NIMET, "Elsewhere", T0.plus(Duration.ofHours(1))));
        report("r1", z, T0);
        assertThat(rule.evaluate(z, T0)).isEmpty();
    }

    @Test
    void otherZoneReportsDoNotCount() {
        String z = zone();
        report("r1", z, T0);
        report("r2", zone(), T0);
        assertThat(rule.evaluate(z, T0)).isEmpty();
    }

    /** End to end: two reporters text "B KNEE" through the router -> one PENDING alert for B. */
    @Test
    void twoReportersThroughRouterCreateAlert() {
        long before = alertsIn("B");
        String p1 = reporter();
        String p2 = reporter();
        router.handle(p1, "B KNEE", sid(), null);
        assertThat(alertsIn("B")).isEqualTo(before);
        router.handle(p2, "B WAIST", sid(), null);
        assertThat(alertsIn("B")).isEqualTo(before + 1);
    }

    private void report(String reporter, String zone, Instant at) {
        reports.saveAndFlush(new Report("whatsapp:+234" + reporter.hashCode(), zone, Level.KNEE, null, at));
    }

    private long alertsIn(String zone) {
        return alerts.findAll().stream().filter(a -> a.getZone().equals(zone)).count();
    }

    private String reporter() {
        Person p = new Person("whatsapp:+234" + (1_000_000_000L + (long) (Math.random() * 8_999_999_999L)));
        p.setRole(Role.REPORTER);
        p.setLanguage(Language.EN);
        p.setZone("B");
        p.setSignupStep(SignupStep.DONE);
        return people.saveAndFlush(p).getPhone();
    }

    private static String zone() {
        return "Z" + UUID.randomUUID();
    }

    private static String sid() {
        return "SM" + UUID.randomUUID().toString().replace("-", "");
    }
}

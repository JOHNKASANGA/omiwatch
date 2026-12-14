package org.omiwatch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.omiwatch.domain.Alert;
import org.omiwatch.domain.AlertStatus;
import org.omiwatch.domain.Language;
import org.omiwatch.domain.Person;
import org.omiwatch.domain.Role;
import org.omiwatch.domain.SignupStep;
import org.omiwatch.domain.Warning;
import org.omiwatch.messaging.MessageSender;
import org.omiwatch.repo.AlertRepository;
import org.omiwatch.repo.PersonRepository;
import org.omiwatch.repo.WarningRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Slice 7 tests: coordinator commands through MessageRouter, the coordinator
 * prompt (sent only after commit), and that nobody else can run commands.
 * Each test uses its own zone so alerts from other tests never interfere.
 */
@SpringBootTest
class CoordinatorFlowTest {

    static final String COORD = "whatsapp:+2340000000001";
    private static final Path DB = Path.of("target", "test-coord-" + UUID.randomUUID() + ".db");
    private static final List<String> ZONES = List.of("A", "B", "C", "D", "E", "F", "G", "H");

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + DB);
        registry.add("omiwatch.zones.ids", () -> String.join(",", ZONES));
        registry.add("omiwatch.coordinator.phone", () -> COORD);
    }

    @Autowired MessageRouter router;
    @Autowired PersonRepository people;
    @Autowired AlertRepository alerts;
    @Autowired WarningRepository warnings;
    @Autowired TransactionTemplate tx;
    @MockitoBean MessageSender sender;

    @BeforeEach
    void reset() {
        clearInvocations(sender);
    }

    /** WARN saves a warning; then one report in that zone fires an alert and prompts the coordinator. */
    @Test
    void warnThenReportFiresAlertAndPrompts() {
        assertThat(coord("WARN A nimet 6 Heavy rain expected")).contains("Warning saved for zone A from NIMET, active for 6 hours");
        Warning w = warnings.findFirstByZoneAndValidUntilAfterOrderByValidUntilDesc("A", Instant.now()).orElseThrow();
        assertThat(w.getText()).isEqualTo("Heavy rain expected");

        String reporter = signedUp(Role.REPORTER, "A");
        send(reporter, "A KNEE");
        Alert alert = alertsIn("A").get(0);
        assertThat(alert.getStatus()).isEqualTo(AlertStatus.PENDING);
        verify(sender, timeout(3000)).send(eq(COORD), contains("Reply YES " + alert.getId()));
    }

    /** WARN after a report re-checks the zone, so the warning alone completes the rule. */
    @Test
    void warnAfterReportFiresAlert() {
        String reporter = signedUp(Role.REPORTER, "B");
        send(reporter, "B KNEE");
        assertThat(alertsIn("B")).isEmpty();
        coord("WARN B NIHSA 3 River rising");
        assertThat(alertsIn("B")).hasSize(1);
        verify(sender, timeout(3000)).send(eq(COORD), contains("zone B"));
    }

    /** Bad WARN arguments are rejected and nothing is saved. */
    @Test
    void badWarnIsRejected() {
        long before = warnings.count();
        assertThat(coord("WARN Z NIMET 6 rain")).startsWith("Use: WARN");
        assertThat(coord("WARN C BBC 6 rain")).startsWith("Use: WARN");
        assertThat(coord("WARN C NIMET 0 rain")).startsWith("Use: WARN");
        assertThat(coord("WARN C NIMET 73 rain")).startsWith("Use: WARN");
        assertThat(coord("WARN C NIMET 6")).startsWith("Use: WARN");
        assertThat(coord("WARN C NIMET 6 " + "x".repeat(301))).startsWith("Use: WARN");
        assertThat(warnings.count()).isEqualTo(before);
    }

    /** REPORTER and RESIDENT change roles of signed-up people; unknown numbers are refused. */
    @Test
    void roleCommands() {
        String phone = signedUp(Role.RESIDENT, "C");
        String plain = phone.replace("whatsapp:", "");
        assertThat(coord("REPORTER " + plain)).contains("is now REPORTER");
        assertThat(people.findByPhone(phone).orElseThrow().getRole()).isEqualTo(Role.REPORTER);
        assertThat(coord("RESIDENT " + phone)).contains("is now RESIDENT");
        assertThat(people.findByPhone(phone).orElseThrow().getRole()).isEqualTo(Role.RESIDENT);
        assertThat(coord("REPORTER +2349999999999")).contains("has not finished signing up");
        assertThat(coord("REPORTER 0801")).startsWith("Use: REPORTER");
        assertThat(coord("REPORTER " + phone.replace("whatsapp:", "WhatsApp:"))).contains("is now REPORTER");

        Person midSignup = new Person("whatsapp:+234" + (1_000_000_000L + (long) (Math.random() * 8_999_999_999L)));
        people.saveAndFlush(midSignup); // step LANGUAGE, not finished
        assertThat(coord("REPORTER " + midSignup.getPhone())).contains("has not finished signing up");
        assertThat(people.findByPhone(midSignup.getPhone()).orElseThrow().getRole()).isEqualTo(Role.RESIDENT);
    }

    /** LIST shows pending alerts; YES approves, NO rejects, a second decision changes nothing. */
    @Test
    void listYesNo() {
        Alert a1 = alerts.saveAndFlush(new Alert("D", "2 reporters in 30 min"));
        Alert a2 = alerts.saveAndFlush(new Alert("E", "2 reporters in 30 min"));
        String list = coord("LIST");
        assertThat(list).contains("Alert " + a1.getId() + ": zone D").contains("Alert " + a2.getId() + ": zone E");

        assertThat(coord("YES " + a1.getId())).contains("approved");
        assertThat(coord("no " + a2.getId())).contains("rejected");
        // YES starts the broadcast, which moves the alert on to SENT.
        assertThat(alerts.findById(a1.getId()).orElseThrow().getStatus()).isIn(AlertStatus.APPROVED, AlertStatus.SENDING, AlertStatus.SENT);
        assertThat(alerts.findById(a1.getId()).orElseThrow().getApprovedBy()).isEqualTo(COORD);
        assertThat(alerts.findById(a2.getId()).orElseThrow().getStatus()).isEqualTo(AlertStatus.REJECTED);

        assertThat(coord("NO " + a1.getId())).contains("is not pending");
        assertThat(alerts.findById(a1.getId()).orElseThrow().getStatus()).isNotEqualTo(AlertStatus.REJECTED);
        assertThat(coord("YES 999999")).contains("is not pending");
        assertThat(coord("YES abc")).startsWith("Use: YES");
    }

    /** WARN text of exactly 300 characters is accepted; WARN in a zone on cooldown sends no second prompt. */
    @Test
    void warnLimitsAndCooldown() {
        assertThat(coord("WARN H OTHER 1 " + "x".repeat(300))).contains("Warning saved");
        assertThat(coord("WARN H OTHER 1 rain \u202Eevil")).startsWith("Use: WARN"); // hidden RTL override
        String r1 = signedUp(Role.REPORTER, "H");
        send(r1, "H KNEE"); // 1 report + warning -> alert + prompt
        assertThat(alertsIn("H")).hasSize(1);
        verify(sender, timeout(3000)).send(eq(COORD), contains("zone H"));
        clearInvocations(sender);
        coord("WARN H NIMET 2 more rain");
        assertThat(alertsIn("H")).hasSize(1);
        verify(sender, after(500).never()).send(anyString(), anyString());
        Alert a = alertsIn("H").get(0);
        coord("NO " + a.getId());
        assertThat(coord("YES " + a.getId())).contains("is not pending");
        assertThat(coord("YES " + a.getId() + " 2")).startsWith("Use: YES");
    }

    /** A sender that only looks like the coordinator (no whatsapp: prefix) is not the coordinator. */
    @Test
    void lookalikeSenderIsNotCoordinator() {
        assertThat(router.handle("+2340000000001", "LIST", sid(), null).orElseThrow()).doesNotStartWith("Commands:")
                .doesNotContain("pending");
    }

    /** The prompt is sent on a sender thread, not the caller's, so a slow Twilio never blocks the webhook. */
    @Test
    void promptIsSentOffTheRequestThread() {
        java.util.concurrent.atomic.AtomicReference<String> thread = new java.util.concurrent.atomic.AtomicReference<>();
        org.mockito.Mockito.doAnswer(inv -> {
            thread.set(Thread.currentThread().getName());
            return null;
        }).when(sender).send(anyString(), anyString());
        String c1 = signedUp(Role.REPORTER, "C");
        String c2 = signedUp(Role.REPORTER, "C");
        send(c1, "C KNEE");
        send(c2, "C KNEE");
        verify(sender, timeout(3000)).send(eq(COORD), contains("zone C"));
        assertThat(thread.get()).startsWith("outbound-");
    }

    /** Unknown text gets the command list. */
    @Test
    void helpForUnknown() {
        assertThat(coord("hello")).startsWith("Commands:");
        assertThat(coord("STOP")).startsWith("Commands:"); // coordinator is never deleted by STOP
    }

    /** Anyone else sending a command gets normal resident handling; nothing changes. */
    @Test
    void nonCoordinatorCannotRunCommands() {
        String resident = signedUp(Role.RESIDENT, "F");
        long warningsBefore = warnings.count();
        assertThat(send(resident, "WARN F NIMET 6 rain")).contains("signed up");
        Alert a = alerts.saveAndFlush(new Alert("F", "test"));
        send(resident, "YES " + a.getId());
        assertThat(warnings.count()).isEqualTo(warningsBefore);
        assertThat(alerts.findById(a.getId()).orElseThrow().getStatus()).isEqualTo(AlertStatus.PENDING);
    }

    /** If the transaction rolls back, the coordinator prompt is never sent. */
    @Test
    void noPromptWhenTransactionRollsBack() {
        String r1 = signedUp(Role.REPORTER, "G");
        String r2 = signedUp(Role.REPORTER, "G");
        send(r1, "G KNEE");
        tx.executeWithoutResult(status -> {
            router.handle(r2, "G KNEE", sid(), null); // would create an alert and queue a prompt
            status.setRollbackOnly();
        });
        assertThat(alertsIn("G")).isEmpty();
        verify(sender, after(500).never()).send(anyString(), anyString());
    }

    private String coord(String text) {
        return router.handle(COORD, text, sid(), null).orElseThrow();
    }

    private String send(String phone, String text) {
        return router.handle(phone, text, sid(), null).orElseThrow();
    }

    private List<Alert> alertsIn(String zone) {
        return alerts.findAll().stream().filter(a -> a.getZone().equals(zone)).toList();
    }

    private String signedUp(Role role, String zone) {
        Person p = new Person("whatsapp:+234" + (1_000_000_000L + (long) (Math.random() * 8_999_999_999L)));
        p.setRole(role);
        p.setLanguage(Language.EN);
        p.setZone(zone);
        p.setSignupStep(SignupStep.DONE);
        return people.saveAndFlush(p).getPhone();
    }

    private static String sid() {
        return "SM" + UUID.randomUUID().toString().replace("-", "");
    }
}

package org.omiwatch.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.omiwatch.domain.Alert;
import org.omiwatch.domain.AlertStatus;
import org.omiwatch.domain.Language;
import org.omiwatch.domain.Person;
import org.omiwatch.domain.Role;
import org.omiwatch.domain.SignupStep;
import org.omiwatch.repo.AlertRepository;
import org.omiwatch.repo.PersonRepository;
import org.omiwatch.service.MessageRouter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Slice 8 tests: YES broadcasts to everyone signed up in the zone, in their own
 * language; SENT, time and count are saved; failures are counted; NO sends
 * nothing; leftover APPROVED alerts are re-sent. Each test uses its own zone.
 */
@SpringBootTest
class BroadcastTest {

    static final String COORD = "whatsapp:+2340000000002";
    static final String FAILING = "whatsapp:+2349999999999";
    private static final Path DB = Path.of("target", "test-broadcast-" + UUID.randomUUID() + ".db");

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + DB);
        registry.add("omiwatch.zones.ids", () -> "A,B,C,D,E,F,G,H,J,K,L");
        registry.add("omiwatch.coordinator.phone", () -> COORD);
    }

    @Autowired MessageRouter router;
    @Autowired AlertRepository alerts;
    @Autowired PersonRepository people;
    @Autowired Broadcaster broadcaster;
    @Autowired TransactionTemplate tx;
    @MockitoBean MessageSender sender;

    @BeforeEach
    void stub() {
        clearInvocations(sender);
        when(sender.send(anyString(), anyString())).thenReturn(true);
        when(sender.send(eq(FAILING), anyString())).thenReturn(false);
    }

    /** YES -> each resident in zone A gets the alert in their language; zone B gets nothing. */
    @Test
    void yesBroadcastsToZoneInEachLanguage() {
        String en = person("A", Language.EN, Role.RESIDENT);
        String yo = person("A", Language.YO, Role.RESIDENT);
        String pcm = person("A", Language.PCM, Role.REPORTER);
        String other = person("B", Language.EN, Role.RESIDENT);
        Alert a = alerts.saveAndFlush(new Alert("A", "2 reporters in 30 min"));

        assertThat(coord("YES " + a.getId())).contains("approved");

        verify(sender, timeout(3000)).send(eq(en), startsWith("FLOOD ALERT, zone A"));
        verify(sender, timeout(3000)).send(eq(yo), startsWith("ÌKÌLỌ̀ ÀKÚNYA OMI, agbègbè A"));
        verify(sender, timeout(3000)).send(eq(pcm), contains("water dey rise"));
        verify(sender, timeout(3000)).send(eq(COORD), contains("sent to 3 people (0 failed)"));
        verify(sender, never()).send(eq(other), anyString());

        Alert sent = waitForSent(a.getId());
        assertThat(sent.getRecipients()).isEqualTo(3);
        assertThat(sent.getSentAt()).isNotNull();
    }

    /** People who have not finished signup do not get alerts. */
    @Test
    void unfinishedSignupIsSkipped() {
        String done = person("C", Language.EN, Role.RESIDENT);
        Person half = new Person("whatsapp:+234" + (1_000_000_000L + (long) (Math.random() * 8_999_999_999L)));
        half.setZone("C");
        half.setSignupStep(SignupStep.ZONE);
        people.saveAndFlush(half);
        Alert a = alerts.saveAndFlush(new Alert("C", "test"));
        coord("YES " + a.getId());
        verify(sender, timeout(3000)).send(eq(done), anyString());
        assertThat(waitForSent(a.getId()).getRecipients()).isEqualTo(1);
        verify(sender, never()).send(eq(half.getPhone()), anyString());
    }

    /** A failed send is counted and reported to the coordinator. */
    @Test
    void failuresAreCounted() {
        person("D", Language.EN, Role.RESIDENT);
        Person failing = new Person(FAILING);
        failing.setZone("D");
        failing.setLanguage(Language.EN);
        failing.setSignupStep(SignupStep.DONE);
        people.saveAndFlush(failing);
        Alert a = alerts.saveAndFlush(new Alert("D", "test"));
        coord("YES " + a.getId());
        verify(sender, timeout(3000)).send(eq(COORD), contains("sent to 1 people (1 failed)"));
        assertThat(waitForSent(a.getId()).getRecipients()).isEqualTo(1);
    }

    /** NO sends nothing to residents. */
    @Test
    void noSendsNothing() {
        String resident = person("H", Language.EN, Role.RESIDENT);
        Alert a = alerts.saveAndFlush(new Alert("H", "test"));
        coord("NO " + a.getId());
        verify(sender, after(500).never()).send(eq(resident), anyString());
        assertThat(alerts.findById(a.getId()).orElseThrow().getStatus()).isEqualTo(AlertStatus.REJECTED);
    }

    /** An alert left APPROVED (e.g. app stopped mid-broadcast) is sent at startup. */
    @Test
    void leftoverApprovedIsResent() {
        String resident = person("J", Language.EN, Role.RESIDENT);
        Alert a = new Alert("J", "test");
        a.setStatus(AlertStatus.APPROVED);
        a = alerts.saveAndFlush(a);
        broadcaster.resendApproved();
        verify(sender, timeout(3000)).send(eq(resident), startsWith("FLOOD ALERT, zone J"));
        assertThat(waitForSent(a.getId()).getStatus()).isEqualTo(AlertStatus.SENT);
    }

    /** An alert that is not APPROVED is never broadcast, even if asked directly. */
    @Test
    void onlyApprovedAlertsAreBroadcast() {
        String resident = person("K", Language.EN, Role.RESIDENT);
        Alert pending = alerts.saveAndFlush(new Alert("K", "test"));
        broadcaster.broadcast(pending.getId());
        verify(sender, never()).send(eq(resident), anyString());
        assertThat(alerts.findById(pending.getId()).orElseThrow().getStatus()).isEqualTo(AlertStatus.PENDING);
    }

    /** A second broadcast of the same alert (race) sends nothing: only the claim winner sends. */
    @Test
    void secondBroadcastOfSameAlertSendsNothing() {
        String resident = person("E", Language.EN, Role.RESIDENT);
        Alert a = new Alert("E", "race");
        a.setStatus(AlertStatus.APPROVED);
        a = alerts.saveAndFlush(a);
        broadcaster.broadcast(a.getId());
        broadcaster.broadcast(a.getId());
        verify(sender, times(1)).send(eq(resident), anyString());
    }

    /** An alert left SENDING by a crash is re-sent at startup. */
    @Test
    void leftoverSendingIsResent() {
        String resident = person("F", Language.EN, Role.RESIDENT);
        Alert a = new Alert("F", "crash");
        a.setStatus(AlertStatus.SENDING);
        a = alerts.saveAndFlush(a);
        broadcaster.resendApproved();
        verify(sender, timeout(3000)).send(eq(resident), startsWith("FLOOD ALERT, zone F"));
        assertThat(waitForSent(a.getId()).getStatus()).isEqualTo(AlertStatus.SENT);
    }

    /**
     * Finishing a broadcast does not write back a stale approved_by: STOP clears it
     * while the messages are going out (after the alert was loaded).
     */
    @Test
    void finishDoesNotRestoreClearedFields() {
        String resident = person("G", Language.EN, Role.RESIDENT);
        Alert a = new Alert("G", "stale");
        a.setStatus(AlertStatus.APPROVED);
        a.setApprovedBy("whatsapp:+2347777777777");
        a = alerts.saveAndFlush(a);
        doAnswer(inv -> {
            tx.executeWithoutResult(st -> alerts.clearApprover("whatsapp:+2347777777777"));
            return true;
        }).when(sender).send(eq(resident), anyString());
        broadcaster.broadcast(a.getId());
        Alert after = alerts.findById(a.getId()).orElseThrow();
        assertThat(after.getStatus()).isEqualTo(AlertStatus.SENT);
        assertThat(after.getApprovedBy()).isNull();
    }

    /** Someone who sends STOP during the broadcast (row deleted) is skipped and not counted. */
    @Test
    void stopDuringBroadcastIsSkipped() {
        String first = person("L", Language.EN, Role.RESIDENT);
        String second = person("L", Language.EN, Role.RESIDENT);
        Long secondId = people.findByPhone(second).orElseThrow().getId();
        doAnswer(inv -> {
            people.deleteById(secondId); // STOP lands while the first message is being sent
            return true;
        }).when(sender).send(eq(first), anyString());
        Alert a = new Alert("L", "stop race");
        a.setStatus(AlertStatus.APPROVED);
        a = alerts.saveAndFlush(a);
        broadcaster.broadcast(a.getId());
        verify(sender, never()).send(eq(second), anyString());
        assertThat(alerts.findById(a.getId()).orElseThrow().getRecipients()).isEqualTo(1);
    }

    private Alert waitForSent(long id) {
        for (int i = 0; i < 60; i++) {
            Alert a = alerts.findById(id).orElseThrow();
            if (a.getStatus() == AlertStatus.SENT) {
                return a;
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        throw new AssertionError("alert " + id + " never reached SENT");
    }

    private String coord(String text) {
        return router.handle(COORD, text, "SM" + UUID.randomUUID().toString().replace("-", ""), null).orElseThrow();
    }

    private String person(String zone, Language lang, Role role) {
        Person p = new Person("whatsapp:+234" + (1_000_000_000L + (long) (Math.random() * 8_999_999_999L)));
        p.setRole(role);
        p.setLanguage(lang);
        p.setZone(zone);
        p.setSignupStep(SignupStep.DONE);
        return people.saveAndFlush(p).getPhone();
    }
}

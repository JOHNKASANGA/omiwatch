package org.omiwatch.messaging;

import java.time.Clock;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.Executor;
import org.omiwatch.config.CoordinatorProperties;
import org.omiwatch.domain.Alert;
import org.omiwatch.domain.AlertStatus;
import org.omiwatch.domain.Person;
import org.omiwatch.domain.SignupStep;
import org.omiwatch.repo.AlertRepository;
import org.omiwatch.repo.PersonRepository;
import org.omiwatch.service.Messages;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends an APPROVED alert to everyone signed up in its zone, each in their own
 * language, then marks it SENT with the time and number reached and tells the
 * coordinator. Runs as one task on the outbound pool (never the webhook thread,
 * never holding a DB connection while calling Twilio). Before sending, the task
 * claims the alert (APPROVED -> SENDING) in one atomic update, so two tasks can
 * never both send it. At startup, alerts left APPROVED or SENDING (the app
 * stopped mid-broadcast) are sent again: a duplicate is better than a missed
 * flood alert.
 */
@Component
public class Broadcaster {

    private static final Logger log = LoggerFactory.getLogger(Broadcaster.class);

    private final AlertRepository alerts;
    private final PersonRepository people;
    private final MessageSender sender;
    private final Messages messages;
    private final CoordinatorProperties coordinator;
    private final Executor outbound;
    private final Clock clock;

    public Broadcaster(AlertRepository alerts, PersonRepository people, MessageSender sender, Messages messages,
                       CoordinatorProperties coordinator, @Qualifier("outboundExecutor") Executor outbound,
                       Clock clock) {
        this.alerts = alerts;
        this.people = people;
        this.sender = sender;
        this.messages = messages;
        this.coordinator = coordinator;
        this.outbound = outbound;
        this.clock = clock;
    }

    /** After the approval commits, hand the broadcast to a sender thread (no network call here). */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onApproved(AlertApproved event) {
        submit(event.alertId());
    }

    /** At startup, re-send alerts left APPROVED or SENDING by a stop or crash. */
    @EventListener(ApplicationReadyEvent.class)
    public void resendApproved() {
        for (Alert a : alerts.findByStatusInOrderByIdAsc(EnumSet.of(AlertStatus.APPROVED, AlertStatus.SENDING))) {
            long id = a.getId();
            // An interrupted broadcast is put back to APPROVED so it can be claimed again.
            alerts.moveStatus(id, AlertStatus.SENDING, AlertStatus.APPROVED);
            submit(id);
        }
    }

    /**
     * Queues one broadcast task. If the queue is full the alert stays APPROVED
     * (re-sent at next startup) and a WARN names the alert. If the task fails
     * mid-way, the alert goes back to APPROVED and a WARN names it.
     */
    void submit(long alertId) {
        try {
            outbound.execute(() -> {
                try {
                    broadcast(alertId);
                } catch (RuntimeException e) {
                    log.warn("Broadcast of alert {} failed ({}); it is back to APPROVED and will be "
                            + "re-sent at next startup.", alertId, e.getClass().getSimpleName());
                    try {
                        alerts.moveStatus(alertId, AlertStatus.SENDING, AlertStatus.APPROVED);
                    } catch (RuntimeException ignored) {
                        // DB unavailable: startup re-send also covers SENDING.
                    }
                }
            });
        } catch (TaskRejectedException e) {
            log.warn("Broadcast of alert {} not queued: send queue full. It stays APPROVED and will be "
                    + "re-sent at next startup.", alertId);
        }
    }

    /**
     * Sends alert alertId to its zone if this task wins the claim (APPROVED ->
     * SENDING). Each repository call is its own short transaction, so no
     * connection is held during Twilio calls. Package-private: only this class
     * and its tests may start a broadcast.
     */
    void broadcast(long alertId) {
        if (alerts.moveStatus(alertId, AlertStatus.APPROVED, AlertStatus.SENDING) != 1) {
            return; // not approved, or another task already took it
        }
        Alert alert = alerts.findById(alertId).orElseThrow();
        List<Person> recipients = people.findByZoneAndSignupStep(alert.getZone(), SignupStep.DONE);
        int sent = 0;
        int attempted = 0;
        for (Person p : recipients) {
            if (!people.existsById(p.getId())) {
                continue; // sent STOP during the broadcast
            }
            attempted++;
            if (sender.send(p.getPhone(), messages.get("alert.broadcast", p.getLanguage(), alert.getZone()))) {
                sent++;
            }
        }
        int failed = attempted - sent;
        if (alerts.markSent(alertId, clock.instant(), sent) != 1) {
            log.warn("Alert {} was not in SENDING when the broadcast finished; SENT not recorded.", alertId);
        }
        log.info("Alert {} broadcast: {} sent, {} failed.", alertId, sent, failed);
        if (coordinator.isConfigured()) {
            sender.send(coordinator.phone(),
                    messages.coordinator("coord.alert.sent", alertId, alert.getZone(), sent, failed));
        }
    }
}

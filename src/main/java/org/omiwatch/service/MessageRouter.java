package org.omiwatch.service;

import java.util.Optional;
import org.omiwatch.config.CoordinatorProperties;
import org.omiwatch.domain.Language;
import org.omiwatch.domain.Person;
import org.omiwatch.domain.Role;
import org.omiwatch.domain.SignupStep;
import org.omiwatch.repo.AlertRepository;
import org.omiwatch.repo.PersonRepository;
import org.omiwatch.repo.ReportRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Decides what to do with one incoming message: skip repeats, send the
 * coordinator's messages to CoordinatorHandler, handle STOP, send unknown
 * numbers to signup, and route known people by role and step.
 * Runs in one transaction, so if anything fails the MessageSid record is rolled
 * back too and Twilio's retry is processed instead of being ignored.
 */
@Service
public class MessageRouter {

    private final MessageLog messageLog;
    private final PersonRepository people;
    private final ReportRepository reports;
    private final AlertRepository alerts;
    private final SignupHandler signup;
    private final ReportHandler reportHandler;
    private final CoordinatorHandler coordinatorHandler;
    private final CoordinatorProperties coordinator;
    private final Messages messages;

    public MessageRouter(MessageLog messageLog, PersonRepository people, ReportRepository reports,
                         AlertRepository alerts, SignupHandler signup, ReportHandler reportHandler,
                         CoordinatorHandler coordinatorHandler, CoordinatorProperties coordinator,
                         Messages messages) {
        this.messageLog = messageLog;
        this.people = people;
        this.reports = reports;
        this.alerts = alerts;
        this.signup = signup;
        this.reportHandler = reportHandler;
        this.coordinatorHandler = coordinatorHandler;
        this.coordinator = coordinator;
        this.messages = messages;
    }

    /**
     * Returns the reply text, or empty for a repeated MessageSid (send nothing).
     * From and MessageSid are validated by the controller. mediaUrl is Twilio's
     * MediaUrl0 for an image attachment (or null); ReportHandler.safeMedia checks it.
     */
    @Transactional
    public Optional<String> handle(String from, String body, String messageSid, String mediaUrl) {
        if (!messageLog.firstTime(messageSid)) {
            return Optional.empty();
        }
        String text = body.trim();
        if (coordinator.isCoordinator(from)) {
            return Optional.of(coordinatorHandler.handle(from, text));
        }
        Optional<Person> person = people.findByPhone(from);

        if (Commands.isStop(text)) {
            return Optional.of(stop(from, person));
        }
        if (person.isEmpty()) {
            return Optional.of(signup.handleNew(from, text));
        }
        Person p = person.get();
        if (p.getSignupStep() != SignupStep.DONE) {
            return Optional.of(signup.handleStep(p, text));
        }
        if (p.getRole() == Role.REPORTER) {
            return Optional.of(reportHandler.handle(p, text, mediaUrl));
        }
        // Residents get their status.
        return Optional.of(messages.get("already.signed", p.getLanguage(), p.getZone()));
    }

    /** Deletes everything tied to the phone, then confirms in the person's language. */
    private String stop(String phone, Optional<Person> person) {
        Language lang = person.map(Person::getLanguage).orElse(null);
        person.ifPresent(people::delete);
        reports.deleteByReporterPhone(phone);
        alerts.clearApprover(phone);
        return messages.get("stopped", lang);
    }
}

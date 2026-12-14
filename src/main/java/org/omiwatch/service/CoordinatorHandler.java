package org.omiwatch.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;
import org.omiwatch.config.ZoneProperties;
import org.omiwatch.domain.Alert;
import org.omiwatch.domain.AlertStatus;
import org.omiwatch.domain.Person;
import org.omiwatch.domain.Role;
import org.omiwatch.domain.SignupStep;
import org.omiwatch.domain.Warning;
import org.omiwatch.domain.WarningSource;
import org.omiwatch.messaging.AlertApproved;
import org.omiwatch.repo.AlertRepository;
import org.omiwatch.repo.PersonRepository;
import org.omiwatch.repo.WarningRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

/**
 * Coordinator commands (English only): WARN, REPORTER, RESIDENT, LIST, YES, NO;
 * anything else (e.g. HELP) gets the command list. Only reached for the exact COORDINATOR_PHONE sender (see MessageRouter).
 * Every argument is validated; anything wrong gets that command's usage line.
 * LIST shows at most 10 alerts to stay well under WhatsApp's message size limit.
 */
@Service
public class CoordinatorHandler {

    static final int MAX_WARNING_HOURS = 72;
    static final int MAX_WARNING_TEXT = 300;
    static final int MAX_LIST = 10;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneOffset.UTC);

    private final PersonRepository people;
    private final WarningRepository warnings;
    private final AlertRepository alerts;
    private final ZoneProperties zones;
    private final AlertRule alertRule;
    private final AlertNotifier notifier;
    private final Messages messages;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public CoordinatorHandler(PersonRepository people, WarningRepository warnings, AlertRepository alerts,
                              ZoneProperties zones, AlertRule alertRule, AlertNotifier notifier,
                              Messages messages, Clock clock, ApplicationEventPublisher events) {
        this.people = people;
        this.warnings = warnings;
        this.alerts = alerts;
        this.zones = zones;
        this.alertRule = alertRule;
        this.notifier = notifier;
        this.messages = messages;
        this.clock = clock;
        this.events = events;
    }

    /** Runs one command from the coordinator and returns the reply. */
    public String handle(String coordinatorPhone, String text) {
        String[] parts = text.trim().split("\\s+");
        String command = parts[0].toUpperCase(Locale.ROOT);
        return switch (command) {
            case "WARN" -> warn(parts);
            case "REPORTER" -> setRole(parts, Role.REPORTER);
            case "RESIDENT" -> setRole(parts, Role.RESIDENT);
            case "LIST" -> list();
            case "YES" -> decide(parts, AlertStatus.APPROVED, coordinatorPhone);
            case "NO" -> decide(parts, AlertStatus.REJECTED, coordinatorPhone);
            default -> help();
        };
    }

    /** WARN <zone> <NIMET|NIHSA|OTHER> <hours 1-72> <text>: saves a warning, then re-checks the zone. */
    private String warn(String[] parts) {
        if (parts.length < 5) {
            return messages.coordinator("coord.warn.usage");
        }
        Optional<String> zone = zones.canonical(parts[1]);
        Optional<WarningSource> source = parseSource(parts[2]);
        Optional<Integer> hours = parseInt(parts[3]).filter(h -> h >= 1 && h <= MAX_WARNING_HOURS);
        String note = String.join(" ", Arrays.copyOfRange(parts, 4, parts.length));
        if (zone.isEmpty() || source.isEmpty() || hours.isEmpty() || note.length() > MAX_WARNING_TEXT
                || hasHiddenCharacters(note)) {
            return messages.coordinator("coord.warn.usage");
        }
        Instant now = clock.instant();
        warnings.save(new Warning(zone.get(), source.get(), note, now.plus(Duration.ofHours(hours.get()))));
        alertRule.evaluate(zone.get(), now).ifPresent(notifier::alertCreated);
        return messages.coordinator("coord.warn.saved", zone.get(), source.get(), hours.get());
    }

    /** REPORTER|RESIDENT <phone>: changes the role of a signed-up person. */
    private String setRole(String[] parts, Role role) {
        if (parts.length != 2) {
            return messages.coordinator("coord.role.usage");
        }
        Optional<String> phone = normalisePhone(parts[1]);
        if (phone.isEmpty()) {
            return messages.coordinator("coord.role.usage");
        }
        Optional<Person> person = people.findByPhone(phone.get()).filter(p -> p.getSignupStep() == SignupStep.DONE);
        if (person.isEmpty()) {
            return messages.coordinator("coord.person.unknown");
        }
        person.get().setRole(role);
        return messages.coordinator("coord.role.set", parts[1], role);
    }

    /** LIST: pending alerts, oldest first, at most MAX_LIST. */
    private String list() {
        String lines = alerts.findByStatusOrderByIdAsc(AlertStatus.PENDING).stream()
                .limit(MAX_LIST)
                .map(a -> messages.coordinator("coord.list.line", a.getId(), a.getZone(), a.getReason(),
                        TIME.format(a.getCreatedAt())))
                .collect(Collectors.joining("\n"));
        return lines.isEmpty() ? messages.coordinator("coord.list.empty") : lines;
    }

    /** YES|NO <id>: approves (then broadcasts) or rejects a PENDING alert; anything else changes nothing. */
    private String decide(String[] parts, AlertStatus decision, String coordinatorPhone) {
        Optional<Long> id = parts.length == 2 ? parseInt(parts[1]).map(Integer::longValue) : Optional.empty();
        if (id.isEmpty()) {
            return messages.coordinator("coord.decide.usage");
        }
        Optional<Alert> alert = alerts.findById(id.get()).filter(a -> a.getStatus() == AlertStatus.PENDING);
        if (alert.isEmpty()) {
            return messages.coordinator("coord.alert.notpending", id.get());
        }
        alert.get().setStatus(decision);
        alert.get().setApprovedBy(coordinatorPhone);
        if (decision == AlertStatus.APPROVED) {
            events.publishEvent(new AlertApproved(id.get())); // broadcast starts after commit
        }
        return messages.coordinator(decision == AlertStatus.APPROVED ? "coord.alert.approved" : "coord.alert.rejected",
                id.get(), alert.get().getZone());
    }

    private String help() {
        return messages.coordinator("coord.help");
    }

    /** Control or invisible formatting characters (e.g. right-to-left overrides) are refused. */
    static boolean hasHiddenCharacters(String text) {
        return text.codePoints().anyMatch(c -> Character.getType(c) == Character.CONTROL
                || Character.getType(c) == Character.FORMAT);
    }

    /** "+2348012345678" or "whatsapp:+2348012345678" -> "whatsapp:+2348012345678"; else empty. */
    static Optional<String> normalisePhone(String text) {
        String candidate = text.regionMatches(true, 0, "whatsapp:", 0, 9)
                ? "whatsapp:" + text.substring(9) : "whatsapp:" + text;
        return candidate.matches("whatsapp:\\+\\d{8,15}") ? Optional.of(candidate) : Optional.empty();
    }

    private static Optional<WarningSource> parseSource(String text) {
        return Arrays.stream(WarningSource.values())
                .filter(s -> s.name().equalsIgnoreCase(text)).findFirst();
    }

    /** Positive whole number of at most 9 digits, else empty. */
    private static Optional<Integer> parseInt(String text) {
        return text.matches("\\d{1,9}") ? Optional.of(Integer.parseInt(text)) : Optional.empty();
    }
}

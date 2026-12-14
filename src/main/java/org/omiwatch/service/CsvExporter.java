package org.omiwatch.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.omiwatch.domain.Alert;
import org.omiwatch.domain.AlertStatus;
import org.omiwatch.domain.Person;
import org.omiwatch.domain.Report;
import org.omiwatch.domain.Role;
import org.omiwatch.domain.SignupStep;
import org.omiwatch.repo.AlertRepository;
import org.omiwatch.repo.PersonRepository;
import org.omiwatch.repo.ReportRepository;
import org.omiwatch.repo.WarningRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Builds the CSV files used as evidence (sign-ups, reports, warnings, alerts and
 * a summary of counts). Phone numbers are masked (234******1234). Every field
 * is quoted, and fields starting with = + - @ (or a tab/CR) get a leading ' so
 * spreadsheet apps never run them as formulas.
 */
@Service
public class CsvExporter {

    private final PersonRepository people;
    private final ReportRepository reports;
    private final WarningRepository warnings;
    private final AlertRepository alerts;

    public CsvExporter(PersonRepository people, ReportRepository reports, WarningRepository warnings,
                       AlertRepository alerts) {
        this.people = people;
        this.reports = reports;
        this.warnings = warnings;
        this.alerts = alerts;
    }

    /** CSV for a table name, or null if the name is not one of the exportable tables. */
    @Transactional(readOnly = true)
    public String export(String table) {
        return switch (table) {
            case "people" -> csv(List.of("id", "phone", "role", "language", "zone", "signup_step", "consent_at", "created_at"),
                    people.findAll().stream().map(p -> List.of(s(p.getId()), mask(p.getPhone()), s(p.getRole()),
                            s(p.getLanguage()), s(p.getZone()), s(p.getSignupStep()), s(p.getConsentAt()),
                            s(p.getCreatedAt()))).toList());
            case "reports" -> csv(List.of("id", "reporter", "zone", "level", "has_photo", "created_at"),
                    reports.findAll().stream().map(r -> List.of(s(r.getId()), mask(r.getReporterPhone()), s(r.getZone()),
                            s(r.getLevel()), s(r.getPhotoUrl() != null), s(r.getCreatedAt()))).toList());
            case "warnings" -> csv(List.of("id", "zone", "source", "text", "valid_until", "created_at"),
                    warnings.findAll().stream().map(w -> List.of(s(w.getId()), s(w.getZone()), s(w.getSource()),
                            s(w.getText()), s(w.getValidUntil()), s(w.getCreatedAt()))).toList());
            case "alerts" -> csv(List.of("id", "zone", "reason", "status", "decided_by", "created_at", "sent_at", "recipients"),
                    alerts.findAll().stream().map(a -> List.of(s(a.getId()), s(a.getZone()), s(a.getReason()),
                            s(a.getStatus()), mask(a.getApprovedBy()), s(a.getCreatedAt()), s(a.getSentAt()),
                            s(a.getRecipients()))).toList());
            case "summary" -> summary();
            default -> null;
        };
    }

    /** One row per metric: metric, group, value. */
    private String summary() {
        List<Person> all = people.findAll();
        List<Person> signedUp = all.stream().filter(p -> p.getSignupStep() == SignupStep.DONE).toList();
        List<Alert> allAlerts = alerts.findAll();
        List<List<String>> rows = new ArrayList<>();
        rows.add(List.of("people_signed_up", "all", s(signedUp.size())));
        counts(signedUp, Person::getZone).forEach((k, v) -> rows.add(List.of("people_signed_up_by_zone", k, s(v))));
        counts(signedUp, p -> s(p.getLanguage())).forEach((k, v) -> rows.add(List.of("people_signed_up_by_language", k, s(v))));
        rows.add(List.of("reporters", "all", s(signedUp.stream().filter(p -> p.getRole() == Role.REPORTER).count())));
        rows.add(List.of("reports", "all", s(reports.count())));
        counts(reports.findAll(), Report::getZone).forEach((k, v) -> rows.add(List.of("reports_by_zone", k, s(v))));
        rows.add(List.of("warnings", "all", s(warnings.count())));
        counts(allAlerts, a -> s(a.getStatus())).forEach((k, v) -> rows.add(List.of("alerts_by_status", k, s(v))));
        rows.add(List.of("alert_messages_delivered", "all", s(allAlerts.stream()
                .filter(a -> a.getStatus() == AlertStatus.SENT).map(Alert::getRecipients)
                .filter(Objects::nonNull).mapToInt(Integer::intValue).sum())));
        return csv(List.of("metric", "group", "value"), rows);
    }

    /** Counts items per key, sorted by key; a null key counts under "". */
    private static <T> Map<String, Long> counts(List<T> items, Function<T, String> key) {
        return items.stream().collect(Collectors.groupingBy(i -> Objects.toString(key.apply(i), ""),
                TreeMap::new, Collectors.counting()));
    }

    /** Header + rows, every field quoted and formula-safe, CRLF line ends. */
    static String csv(List<String> header, List<List<String>> rows) {
        StringBuilder out = new StringBuilder();
        line(out, header);
        rows.forEach(r -> line(out, r));
        return out.toString();
    }

    private static void line(StringBuilder out, List<String> fields) {
        out.append(fields.stream().map(CsvExporter::field).collect(Collectors.joining(","))).append("\r\n");
    }

    /** Neutralises formula starters, doubles quotes, wraps in quotes. */
    static String field(String value) {
        String v = value == null ? "" : value;
        if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }

    /**
     * "whatsapp:+2348012345678" -> "234******5678" (country code and last 4 kept);
     * no leading "+", so spreadsheets do not treat it as a formula; null -> "".
     */
    static String mask(String phone) {
        if (phone == null) {
            return "";
        }
        String digits = phone.replace("whatsapp:", "").replace("+", "");
        if (digits.length() <= 7) {
            return "***";
        }
        return digits.substring(0, 3) + "*".repeat(digits.length() - 7) + digits.substring(digits.length() - 4);
    }

    /** Text for one field: Instants as ISO-8601 (UTC), null as "". */
    private static String s(Object o) {
        if (o instanceof Instant i) {
            return i.toString();
        }
        return o == null ? "" : o.toString();
    }
}

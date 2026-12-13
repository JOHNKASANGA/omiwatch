package org.omiwatch.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import org.omiwatch.config.ZoneProperties;
import org.omiwatch.domain.Level;
import org.omiwatch.domain.Person;
import org.omiwatch.domain.Report;
import org.omiwatch.repo.ReportRepository;
import org.springframework.stereotype.Service;

/**
 * Water-level reports from reporters, e.g. "A KNEE" or "knee a" (zone and level
 * in either order; 1/2/3 also mean ANKLE/KNEE/WAIST). Anything else gets the
 * format guide and nothing is saved. Each saved report is checked by AlertRule.
 */
@Service
public class ReportHandler {

    /** Only Twilio-hosted media links are stored. The trailing slash pins the host. */
    static final String TWILIO_MEDIA_PREFIX = "https://api.twilio.com/";

    /** Longest media link stored; Twilio's are about 150 characters. */
    static final int MAX_MEDIA_URL = 512;

    private final ReportRepository reports;
    private final ZoneProperties zones;
    private final Messages messages;
    private final AlertRule alertRule;
    private final AlertNotifier notifier;
    private final Clock clock;

    public ReportHandler(ReportRepository reports, ZoneProperties zones, Messages messages,
                         AlertRule alertRule, AlertNotifier notifier, Clock clock) {
        this.reports = reports;
        this.zones = zones;
        this.messages = messages;
        this.alertRule = alertRule;
        this.notifier = notifier;
        this.clock = clock;
    }

    /** Saves a valid report and confirms; otherwise explains the format. */
    public String handle(Person reporter, String body, String mediaUrl) {
        String[] parts = body.split("\\s+"); // body already trimmed by the router
        if (parts.length != 2) {
            return formatGuide(reporter);
        }
        Optional<String> zone = zones.canonical(parts[0]).or(() -> zones.canonical(parts[1]));
        Optional<Level> level = parseLevel(parts[1]).or(() -> parseLevel(parts[0]));
        if (zone.isEmpty() || level.isEmpty()) {
            return formatGuide(reporter);
        }
        Instant now = clock.instant();
        reports.saveAndFlush(new Report(reporter.getPhone(), zone.get(), level.get(), safeMedia(mediaUrl), now));
        alertRule.evaluate(zone.get(), now).ifPresent(notifier::alertCreated);
        return messages.get("report.received", reporter.getLanguage(), zone.get(), level.get().name());
    }

    private String formatGuide(Person reporter) {
        return messages.get("report.format", reporter.getLanguage(), String.join(", ", zones.ids()));
    }

    /** ANKLE/KNEE/WAIST in any case, or 1/2/3. */
    public static Optional<Level> parseLevel(String text) {
        return switch (text.toUpperCase(Locale.ROOT)) {
            case "ANKLE", "1" -> Optional.of(Level.ANKLE);
            case "KNEE", "2" -> Optional.of(Level.KNEE);
            case "WAIST", "3" -> Optional.of(Level.WAIST);
            default -> Optional.empty();
        };
    }

    /**
     * Keeps the photo link only if Twilio hosts it, it is not too long, and it is
     * plain printable ASCII; anything else is dropped. Storing only: a future slice
     * that fetches photos must also parse the URI and check the account path.
     */
    static String safeMedia(String mediaUrl) {
        if (mediaUrl == null || mediaUrl.length() > MAX_MEDIA_URL
                || !mediaUrl.startsWith(TWILIO_MEDIA_PREFIX)
                || !mediaUrl.chars().allMatch(c -> c > 32 && c < 127)) {
            return null;
        }
        return mediaUrl;
    }
}

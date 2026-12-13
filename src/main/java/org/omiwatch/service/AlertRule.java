package org.omiwatch.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.omiwatch.domain.Alert;
import org.omiwatch.domain.Warning;
import org.omiwatch.repo.AlertRepository;
import org.omiwatch.repo.ReportRepository;
import org.omiwatch.repo.WarningRepository;
import org.springframework.stereotype.Service;

/**
 * Decides whether a zone needs an alert. Fires when 2+ different reporters
 * reported it in the last 30 minutes, or 1 reporter did while an official
 * warning is active. One report alone never fires. A zone gets at most one
 * alert per 2 hours (rejected ones included), so the coordinator is not asked
 * twice about the same flood.
 *
 * Windows: reports count if createdAt is in (now-30min, now]; an alert blocks if
 * createdAt > now-2h; a warning is active if validUntil > now. The check-then-save
 * is race-free only because the connection pool has one connection (one writer);
 * raising hikari.maximum-pool-size needs a lock or unique guard here.
 */
@Service
public class AlertRule {

    static final Duration REPORT_WINDOW = Duration.ofMinutes(30);
    static final Duration ALERT_COOLDOWN = Duration.ofHours(2);

    private final ReportRepository reports;
    private final WarningRepository warnings;
    private final AlertRepository alerts;

    public AlertRule(ReportRepository reports, WarningRepository warnings, AlertRepository alerts) {
        this.reports = reports;
        this.warnings = warnings;
        this.alerts = alerts;
    }

    /** Checks the zone at time now; creates and returns a PENDING alert if the rule fires. */
    public Optional<Alert> evaluate(String zone, Instant now) {
        if (alerts.existsByZoneAndCreatedAtAfter(zone, now.minus(ALERT_COOLDOWN))) {
            return Optional.empty();
        }
        long reporters = reports.countDistinctReporters(zone, now.minus(REPORT_WINDOW), now);
        if (reporters >= 2) {
            return Optional.of(alerts.save(new Alert(zone, reporters + " reporters in 30 min", now)));
        }
        if (reporters == 1) {
            Optional<Warning> warning = warnings.findFirstByZoneAndValidUntilAfterOrderByValidUntilDesc(zone, now);
            if (warning.isPresent()) {
                String reason = "1 report + " + warning.get().getSource() + " warning";
                return Optional.of(alerts.save(new Alert(zone, reason, now)));
            }
        }
        return Optional.empty();
    }
}

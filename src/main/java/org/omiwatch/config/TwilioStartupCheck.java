package org.omiwatch.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Logs a warning at startup if Twilio settings or zones are missing, so a 403 on
 * every webhook (or every zone rejected) has an obvious cause. Never logs secret values.
 */
@Component
public class TwilioStartupCheck {

    private static final Logger log = LoggerFactory.getLogger(TwilioStartupCheck.class);

    private final TwilioProperties twilio;
    private final ZoneProperties zones;

    public TwilioStartupCheck(TwilioProperties twilio, ZoneProperties zones) {
        this.twilio = twilio;
        this.zones = zones;
    }

    /** Runs once the app is ready. */
    @EventListener(ApplicationReadyEvent.class)
    public void warnIfNotConfigured() {
        if (!twilio.isConfigured()) {
            log.warn("Twilio webhook verification not configured (TWILIO_AUTH_TOKEN / WEBHOOK_URL); "
                    + "all /whatsapp requests will be rejected with 403.");
        }
        if (zones.ids().isEmpty()) {
            log.warn("No zones configured (ZONES); every zone a user sends will be rejected.");
        }
        zones.ids().stream()
                .filter(z -> org.omiwatch.service.ReportHandler.parseLevel(z).isPresent())
                .forEach(z -> log.warn("Zone id '{}' is also a water-level word; reports may be misread. "
                        + "Use letters or names for zones.", z));
    }
}

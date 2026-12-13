package org.omiwatch.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Logs one warning at startup if Twilio settings are missing, so a 403 on every
 * webhook has an obvious cause. Never logs the values themselves.
 */
@Component
public class TwilioStartupCheck {

    private static final Logger log = LoggerFactory.getLogger(TwilioStartupCheck.class);

    private final TwilioProperties twilio;

    public TwilioStartupCheck(TwilioProperties twilio) {
        this.twilio = twilio;
    }

    /** Runs once the app is ready. */
    @EventListener(ApplicationReadyEvent.class)
    public void warnIfNotConfigured() {
        if (!twilio.isConfigured()) {
            log.warn("Twilio webhook verification not configured (TWILIO_AUTH_TOKEN / WEBHOOK_URL); "
                    + "all /whatsapp requests will be rejected with 403.");
        }
    }
}

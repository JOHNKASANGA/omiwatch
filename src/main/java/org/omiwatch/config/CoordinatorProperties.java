package org.omiwatch.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The coordinator's WhatsApp number (e.g. whatsapp:+2348012345678). Only messages
 * from exactly this sender are treated as coordinator commands.
 *
 * @param phone coordinator sender; blank = no coordinator (commands disabled).
 */
@ConfigurationProperties(prefix = "omiwatch.coordinator")
public record CoordinatorProperties(String phone) {

    /** True if from is the configured coordinator (exact match, never when unset or malformed). */
    public boolean isCoordinator(String from) {
        return isConfigured() && phone.equals(from);
    }

    /** Hides the number in logs. */
    @Override
    public String toString() {
        return "CoordinatorProperties[phone=***]";
    }

    /** True when a coordinator number is set and has the whatsapp:+digits form. */
    public boolean isConfigured() {
        return phone != null && phone.matches("whatsapp:\\+\\d{8,15}");
    }
}

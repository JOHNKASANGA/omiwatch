package org.omiwatch.messaging;

/**
 * A WhatsApp message to send once the current database transaction commits.
 *
 * @param to   recipient, e.g. whatsapp:+2348012345678
 * @param text message text (already in the right language)
 */
public record OutboundMessage(String to, String text) {

    /** Hides the phone so it never appears in logs. */
    @Override
    public String toString() {
        return "OutboundMessage[to=***, length=" + text.length() + "]";
    }
}

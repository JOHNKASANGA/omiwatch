package org.omiwatch.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Twilio settings, read from application.properties (which reads env vars).
 *
 * @param authToken  Twilio auth token; signs every webhook request. Secret.
 * @param webhookUrl   the exact public URL Twilio posts to (e.g. https://x.duckdns.org/whatsapp).
 *                     Needed because behind a proxy the app sees a different URL than Twilio signed.
 * @param accountSid   Twilio account SID, used to send messages (slice 7+).
 * @param whatsappFrom sender number for outgoing messages, e.g. whatsapp:+14155238886.
 */
@ConfigurationProperties(prefix = "omiwatch.twilio")
public record TwilioProperties(String authToken, String webhookUrl, String accountSid, String whatsappFrom) {

    /** True only when both values are set; without them no request can be verified. */
    public boolean isConfigured() {
        return authToken != null && !authToken.isBlank()
                && webhookUrl != null && !webhookUrl.isBlank();
    }

    /** True when outgoing messages can be sent (SID, token and sender number set). */
    public boolean canSend() {
        return accountSid != null && !accountSid.isBlank()
                && authToken != null && !authToken.isBlank()
                && whatsappFrom != null && !whatsappFrom.isBlank();
    }

    /** Hides the token so it never appears in logs, errors or debugger output. */
    @Override
    public String toString() {
        return "TwilioProperties[authToken=***, webhookUrl=" + webhookUrl
                + ", accountSid=***, whatsappFrom=" + whatsappFrom + "]";
    }
}

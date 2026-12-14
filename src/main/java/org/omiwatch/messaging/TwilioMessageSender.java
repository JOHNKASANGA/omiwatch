package org.omiwatch.messaging;

import com.twilio.exception.ApiException;
import com.twilio.http.NetworkHttpClient;
import com.twilio.http.TwilioRestClient;
import com.twilio.rest.api.v2010.account.Message;
import com.twilio.type.PhoneNumber;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.core5.util.Timeout;
import org.omiwatch.config.TwilioProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Sends WhatsApp messages through Twilio's REST API. Skips (with a warning) when
 * sending is not configured. Never logs phone numbers or message text.
 * Short timeouts stop a slow Twilio API from tying up one of the two sender
 * threads (sends run on the outboundExecutor pool, not the webhook thread).
 */
@Component
public class TwilioMessageSender implements MessageSender {

    private static final Logger log = LoggerFactory.getLogger(TwilioMessageSender.class);
    private static final Timeout CONNECT_TIMEOUT = Timeout.ofSeconds(3);
    private static final Timeout RESPONSE_TIMEOUT = Timeout.ofSeconds(5);

    private final TwilioProperties twilio;
    private TwilioRestClient client;

    public TwilioMessageSender(TwilioProperties twilio) {
        this.twilio = twilio;
    }

    @Override
    public boolean send(String to, String text) {
        if (!twilio.canSend()) {
            log.warn("Twilio sending not configured; outgoing message skipped.");
            return false;
        }
        try {
            Message.creator(new PhoneNumber(to), new PhoneNumber(twilio.whatsappFrom()), text).create(client());
            return true;
        } catch (ApiException e) {
            // e.g. outside WhatsApp's 24-hour window; the coordinator can still use LIST.
            log.warn("Twilio send failed (code {}).", e.getCode());
            return false;
        } catch (RuntimeException e) {
            log.warn("Twilio send failed ({}).", e.getClass().getSimpleName());
            return false;
        }
    }

    /** One client with short timeouts, created on first use. */
    private synchronized TwilioRestClient client() {
        if (client == null) {
            RequestConfig timeouts = RequestConfig.custom()
                    .setConnectTimeout(CONNECT_TIMEOUT)
                    .setResponseTimeout(RESPONSE_TIMEOUT)
                    .build();
            client = new TwilioRestClient.Builder(twilio.accountSid(), twilio.authToken())
                    .httpClient(new NetworkHttpClient(timeouts))
                    .build();
        }
        return client;
    }
}

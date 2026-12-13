package org.omiwatch.web;

import com.twilio.security.RequestValidator;
import com.twilio.twiml.MessagingResponse;
import com.twilio.twiml.messaging.Body;
import com.twilio.twiml.messaging.Message;
import jakarta.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
import org.omiwatch.config.TwilioProperties;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Receives every incoming WhatsApp message from Twilio.
 * Flow: verify Twilio's signature -> read From/Body -> reply with TwiML.
 * Slice 2 only replies "Got it"; later slices hand the message to the router.
 */
@RestController
public class WhatsAppWebhookController {

    static final String GOT_IT = "Got it";
    static final String HELP = "Message received with no text. Please send a text message.";

    /** WhatsApp sender as Twilio sends it: "whatsapp:+" then 8-15 digits. */
    static final Pattern SENDER = Pattern.compile("whatsapp:\\+\\d{8,15}");

    private final TwilioProperties twilio;

    public WhatsAppWebhookController(TwilioProperties twilio) {
        this.twilio = twilio;
    }

    /**
     * POST /whatsapp. Twilio sends form fields (From, Body, ...) and an
     * X-Twilio-Signature header. Unsigned or wrongly signed requests get 403;
     * a signed request with a malformed or missing From gets 400.
     */
    @PostMapping(value = "/whatsapp",
            consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE,
            produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<String> receive(
            HttpServletRequest request,
            @RequestHeader(name = "X-Twilio-Signature", required = false) String signature) {

        Map<String, String> params = firstValues(request);
        if (!isFromTwilio(params, signature)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        String from = params.getOrDefault("From", "");
        if (!SENDER.matcher(from).matches()) {
            return ResponseEntity.badRequest().build();
        }

        String body = params.getOrDefault("Body", "").trim();
        String reply = body.isEmpty() ? HELP : GOT_IT;
        return ResponseEntity.ok(twiml(reply));
    }

    /** Fails closed: no token/URL configured, or no signature, means reject. */
    private boolean isFromTwilio(Map<String, String> params, String signature) {
        if (!twilio.isConfigured() || signature == null || signature.isBlank()) {
            return false;
        }
        return new RequestValidator(twilio.authToken()).validate(twilio.webhookUrl(), params, signature);
    }

    /** Twilio signs single values per field, so keep the first value of each. */
    private static Map<String, String> firstValues(HttpServletRequest request) {
        Map<String, String> out = new HashMap<>();
        request.getParameterMap().forEach((k, v) -> out.put(k, v.length > 0 ? v[0] : ""));
        return out;
    }

    /** Builds a TwiML reply; the Twilio library escapes the text safely. */
    private static String twiml(String text) {
        Message message = new Message.Builder().body(new Body.Builder(text).build()).build();
        return new MessagingResponse.Builder().message(message).build().toXml();
    }
}

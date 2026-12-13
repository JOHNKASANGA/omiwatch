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
import org.omiwatch.service.MessageLog;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Receives every incoming WhatsApp message from Twilio.
 * Flow: verify Twilio's signature -> validate From and MessageSid -> skip repeats
 * (MessageLog) -> reply with TwiML. Currently replies "Got it"; slice 4 hands the
 * message to the router.
 */
@RestController
public class WhatsAppWebhookController {

    static final String GOT_IT = "Got it";
    static final String HELP = "Message received with no text. Please send a text message.";

    /** WhatsApp sender as Twilio sends it: "whatsapp:+" then 8-15 digits. */
    static final Pattern SENDER = Pattern.compile("whatsapp:\\+\\d{8,15}");

    /** Twilio message id: SM or MM followed by 32 lowercase hex characters. */
    static final Pattern MESSAGE_SID = Pattern.compile("(SM|MM)[0-9a-f]{32}");

    private final TwilioProperties twilio;
    private final MessageLog messageLog;

    public WhatsAppWebhookController(TwilioProperties twilio, MessageLog messageLog) {
        this.twilio = twilio;
        this.messageLog = messageLog;
    }

    /**
     * POST /whatsapp. Twilio sends form fields (From, Body, ...) and an
     * X-Twilio-Signature header. Unsigned or wrongly signed requests get 403;
     * a signed request with a malformed or missing From or MessageSid gets 400;
     * a MessageSid already handled gets an empty reply (no second processing).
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
        String sid = params.getOrDefault("MessageSid", "");
        if (!SENDER.matcher(from).matches() || !MESSAGE_SID.matcher(sid).matches()) {
            return ResponseEntity.badRequest().build();
        }
        if (!messageLog.firstTime(sid)) {
            return ResponseEntity.ok(new MessagingResponse.Builder().build().toXml());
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

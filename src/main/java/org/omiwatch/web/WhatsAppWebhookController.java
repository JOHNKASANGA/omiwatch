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
import org.omiwatch.repo.InboundMessageRepository;
import org.omiwatch.service.MessageRouter;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.TransactionException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Receives every incoming WhatsApp message from Twilio.
 * Flow: verify Twilio's signature -> validate From and MessageSid -> hand to
 * MessageRouter (which skips repeats) -> reply with TwiML.
 */
@RestController
public class WhatsAppWebhookController {

    /** WhatsApp sender as Twilio sends it: "whatsapp:+" then 8-15 digits. */
    static final Pattern SENDER = Pattern.compile("whatsapp:\\+\\d{8,15}");

    /** Twilio message id: SM or MM followed by 32 lowercase hex characters. */
    static final Pattern MESSAGE_SID = Pattern.compile("(SM|MM)[0-9a-f]{32}");

    private final TwilioProperties twilio;
    private final MessageRouter router;
    private final InboundMessageRepository inbound;

    public WhatsAppWebhookController(TwilioProperties twilio, MessageRouter router,
                                     InboundMessageRepository inbound) {
        this.twilio = twilio;
        this.router = router;
        this.inbound = inbound;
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

        String body = params.getOrDefault("Body", "");
        // Attached photo, if any: only image attachments count as photos.
        String mediaType = params.getOrDefault("MediaContentType0", "");
        String mediaUrl = mediaType.startsWith("image/") ? params.get("MediaUrl0") : null;
        try {
            return ResponseEntity.ok(router.handle(from, body, sid, mediaUrl)
                    .map(WhatsAppWebhookController::twiml)
                    .orElseGet(WhatsAppWebhookController::emptyReply));
        } catch (DataAccessException | TransactionException e) {
            // A copy of the same message committed first (race): treat as a repeat.
            boolean handledElsewhere;
            try {
                handledElsewhere = inbound.existsById(sid);
            } catch (DataAccessException recheck) {
                e.addSuppressed(recheck); // keep the original error in the logs
                throw e;
            }
            if (handledElsewhere) {
                return ResponseEntity.ok(emptyReply());
            }
            throw e; // real failure: 500, Twilio retries, nothing was stored
        }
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

    /** TwiML with no message: Twilio sends nothing back to the user. */
    private static String emptyReply() {
        return new MessagingResponse.Builder().build().toXml();
    }

    /** Builds a TwiML reply; the Twilio library escapes the text safely. */
    private static String twiml(String text) {
        Message message = new Message.Builder().body(new Body.Builder(text).build()).build();
        return new MessagingResponse.Builder().message(message).build().toXml();
    }
}

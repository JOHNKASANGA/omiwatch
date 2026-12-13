package org.omiwatch.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.TreeMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Slice 2 tests. Uses a fake auth token and signs requests the same way Twilio
 * does (HMAC-SHA1 over URL + sorted params), so no real secrets are needed.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:sqlite:target/test-slice2.db",
        "omiwatch.twilio.auth-token=" + WhatsAppWebhookControllerTest.TOKEN,
        "omiwatch.twilio.webhook-url=" + WhatsAppWebhookControllerTest.URL
})
@AutoConfigureMockMvc
class WhatsAppWebhookControllerTest {

    static final String TOKEN = "test-auth-token";
    static final String URL = "https://example.test/whatsapp";

    @Autowired
    private MockMvc mvc;

    /** Happy path: a correctly signed message gets 200 and "Got it" in TwiML. */
    @Test
    void signedMessageGetsGotIt() throws Exception {
        Map<String, String> params = withSid(Map.of("From", "whatsapp:+2348000000000", "Body", "Hi"));
        mvc.perform(form(params).header("X-Twilio-Signature", sign(params)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_XML))
                .andExpect(content().string(containsString("<Message><Body>Got it</Body></Message>")));
    }

    /** Failure: no signature header -> 403. */
    @Test
    void missingSignatureIsForbidden() throws Exception {
        Map<String, String> params = withSid(Map.of("From", "whatsapp:+2348000000000", "Body", "Hi"));
        mvc.perform(form(params)).andExpect(status().isForbidden());
    }

    /** Failure: signature made for different content (tampered body) -> 403. */
    @Test
    void wrongSignatureIsForbidden() throws Exception {
        Map<String, String> signed = withSid(Map.of("From", "whatsapp:+2348000000000", "Body", "Hi"));
        Map<String, String> sent = new java.util.HashMap<>(signed);
        sent.put("Body", "Changed");
        mvc.perform(form(sent).header("X-Twilio-Signature", sign(signed)))
                .andExpect(status().isForbidden());
    }

    /** Edge case: empty Body still gets 200 with the help text, not a crash. */
    @Test
    void emptyBodyGetsHelp() throws Exception {
        Map<String, String> params = withSid(Map.of("From", "whatsapp:+2348000000000", "Body", ""));
        mvc.perform(form(params).header("X-Twilio-Signature", sign(params)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(WhatsAppWebhookController.HELP)));
    }

    /** Edge case: text with XML characters is escaped in the reply, never echoed raw. */
    @Test
    void replyNeverEchoesRawInput() throws Exception {
        Map<String, String> params = withSid(Map.of("From", "whatsapp:+2348000000000", "Body", "<script>x</script>"));
        mvc.perform(form(params).header("X-Twilio-Signature", sign(params)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("<script>"))));
    }

    /** Failure: correctly signed but From is not a WhatsApp number -> 400. */
    @Test
    void malformedSenderIsBadRequest() throws Exception {
        Map<String, String> params = withSid(Map.of("From", "+2348000000000", "Body", "Hi"));
        mvc.perform(form(params).header("X-Twilio-Signature", sign(params)))
                .andExpect(status().isBadRequest());
    }

    /** Failure: correctly signed but From missing -> 400. */
    @Test
    void missingSenderIsBadRequest() throws Exception {
        Map<String, String> params = withSid(Map.of("Body", "Hi"));
        mvc.perform(form(params).header("X-Twilio-Signature", sign(params)))
                .andExpect(status().isBadRequest());
    }

    /** Failure: signed for a different URL (proxy/WEBHOOK_URL mismatch) -> 403. */
    @Test
    void signatureForOtherUrlIsForbidden() throws Exception {
        Map<String, String> params = withSid(Map.of("From", "whatsapp:+2348000000000", "Body", "Hi"));
        mvc.perform(form(params).header("X-Twilio-Signature", sign("https://other.test/whatsapp", params)))
                .andExpect(status().isForbidden());
    }

    /** Edge case: missing or malformed MessageSid on a signed request -> 400. */
    @Test
    void badMessageSidIsBadRequest() throws Exception {
        Map<String, String> params = Map.of("From", "whatsapp:+2348000000000", "Body", "Hi", "MessageSid", "nope");
        mvc.perform(form(params).header("X-Twilio-Signature", sign(params)))
                .andExpect(status().isBadRequest());
    }

    /** Replay: the same MessageSid twice -> first gets "Got it", second an empty reply. */
    @Test
    void repeatedMessageSidIsIgnored() throws Exception {
        Map<String, String> params = withSid(Map.of("From", "whatsapp:+2348000000000", "Body", "Hi"));
        mvc.perform(form(params).header("X-Twilio-Signature", sign(params)))
                .andExpect(content().string(containsString("Got it")));
        mvc.perform(form(params).header("X-Twilio-Signature", sign(params)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<Response/>")));
    }

    /** Adds a fresh, valid MessageSid so each test message is new. */
    static Map<String, String> withSid(Map<String, String> params) {
        Map<String, String> out = new java.util.HashMap<>(params);
        out.put("MessageSid", "SM" + java.util.UUID.randomUUID().toString().replace("-", ""));
        return out;
    }

    /** Builds a form POST to /whatsapp with the given fields. */
    private static MockHttpServletRequestBuilder form(Map<String, String> params) {
        MockHttpServletRequestBuilder b = post("/whatsapp").contentType(MediaType.APPLICATION_FORM_URLENCODED);
        params.forEach(b::param);
        return b;
    }

    /** Twilio's scheme: base64(HMAC-SHA1(token, URL + each key+value in key order)). */
    static String sign(Map<String, String> params) throws Exception {
        return sign(URL, params);
    }

    /** Same scheme, signed for a given URL. */
    static String sign(String url, Map<String, String> params) throws Exception {
        StringBuilder data = new StringBuilder(url);
        new TreeMap<>(params).forEach((k, v) -> data.append(k).append(v));
        Mac mac = Mac.getInstance("HmacSHA1");
        mac.init(new SecretKeySpec(TOKEN.getBytes(StandardCharsets.UTF_8), "HmacSHA1"));
        return Base64.getEncoder().encodeToString(mac.doFinal(data.toString().getBytes(StandardCharsets.UTF_8)));
    }
}

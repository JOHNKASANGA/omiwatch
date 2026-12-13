package org.omiwatch.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Fail-closed check: with no auth token configured, even a validly signed
 * request is rejected.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:sqlite:target/test-unconfigured-${random.uuid}.db",
        "omiwatch.twilio.auth-token=",
        "omiwatch.twilio.webhook-url=" + WhatsAppWebhookControllerTest.URL
})
@AutoConfigureMockMvc
class WhatsAppWebhookUnconfiguredTest {

    @Autowired
    private MockMvc mvc;

    /** No token configured -> 403 regardless of the signature sent. */
    @Test
    void unconfiguredRejectsSignedRequest() throws Exception {
        Map<String, String> params = WhatsAppWebhookControllerTest.withSid(Map.of("From", "whatsapp:+2348000000000", "Body", "Hi"));
        mvc.perform(post("/whatsapp").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("From", params.get("From")).param("Body", params.get("Body"))
                        .param("MessageSid", params.get("MessageSid"))
                        .header("X-Twilio-Signature", WhatsAppWebhookControllerTest.sign(params)))
                .andExpect(status().isForbidden());
    }
}

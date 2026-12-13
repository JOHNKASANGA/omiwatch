package org.omiwatch.web;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.omiwatch.domain.InboundMessage;
import org.omiwatch.repo.InboundMessageRepository;
import org.omiwatch.service.MessageRouter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.UnexpectedRollbackException;

/**
 * Race: another copy of the same message commits first, so this request's
 * transaction fails. The controller must answer with an empty reply, not a 500.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:sqlite:target/test-race-" + "${random.uuid}" + ".db",
        "omiwatch.twilio.auth-token=" + WhatsAppWebhookControllerTest.TOKEN,
        "omiwatch.twilio.webhook-url=" + WhatsAppWebhookControllerTest.URL
})
@AutoConfigureMockMvc
class WebhookRaceTest {

    @Autowired MockMvc mvc;
    @Autowired InboundMessageRepository inbound;
    @MockitoSpyBean MessageRouter router;

    /** The other copy's SID is committed, then this request's commit fails -> empty reply. */
    @Test
    void duplicateCopyGetsEmptyReply() throws Exception {
        Map<String, String> params = WhatsAppWebhookControllerTest.withSid(
                Map.of("From", "whatsapp:+2348000000000", "Body", "Hi"));
        // The other copy has already committed its SID...
        inbound.saveAndFlush(new InboundMessage(params.get("MessageSid")));
        // ...and this request's transaction fails on commit.
        doAnswer(inv -> {
            throw new UnexpectedRollbackException("rolled back");
        }).when(router).handle(anyString(), anyString(), anyString(), org.mockito.ArgumentMatchers.any());

        mvc.perform(form(params).header("X-Twilio-Signature", WhatsAppWebhookControllerTest.sign(params)))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("<Response/>")));
    }

    /** No SID stored and the transaction fails -> real error, not swallowed. */
    @Test
    void realFailureIsNotSwallowed() {
        Map<String, String> params = WhatsAppWebhookControllerTest.withSid(
                Map.of("From", "whatsapp:+2348000000000", "Body", "Hi"));
        doAnswer(inv -> {
            throw new UnexpectedRollbackException("rolled back");
        }).when(router).handle(anyString(), anyString(), anyString(), org.mockito.ArgumentMatchers.any());

        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                mvc.perform(form(params).header("X-Twilio-Signature", WhatsAppWebhookControllerTest.sign(params))))
                .hasRootCauseInstanceOf(UnexpectedRollbackException.class);
    }

    private static MockHttpServletRequestBuilder form(Map<String, String> params) {
        MockHttpServletRequestBuilder b = post("/whatsapp").contentType(MediaType.APPLICATION_FORM_URLENCODED);
        params.forEach(b::param);
        return b;
    }
}

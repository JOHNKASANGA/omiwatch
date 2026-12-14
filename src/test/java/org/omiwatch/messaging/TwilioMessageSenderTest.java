package org.omiwatch.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import org.junit.jupiter.api.Test;
import org.omiwatch.config.TwilioProperties;

/** Without credentials the sender skips quietly instead of throwing or calling Twilio. */
class TwilioMessageSenderTest {

    @Test
    void unconfiguredSenderSkips() {
        TwilioMessageSender sender = new TwilioMessageSender(new TwilioProperties("", "", "", ""));
        assertThatCode(() -> sender.send("whatsapp:+2348000000000", "hi")).doesNotThrowAnyException();
        assertThat(sender.send("whatsapp:+2348000000000", "hi")).isFalse();
    }

    /** Account SID and token never appear in toString (logs, errors). */
    @Test
    void propertiesHideSecrets() {
        String text = new TwilioProperties("tok-secret", "https://x/whatsapp", "AC-secret", "whatsapp:+1").toString();
        assertThat(text).doesNotContain("tok-secret").doesNotContain("AC-secret");
    }

    @Test
    void outboundMessageHidesPhone() {
        assertThat(new OutboundMessage("whatsapp:+2348000000000", "hi").toString())
                .doesNotContain("2348000000000");
    }
}

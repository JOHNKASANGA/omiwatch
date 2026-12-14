package org.omiwatch.messaging;

/** Sends one WhatsApp message. Twilio in production; a mock in tests. */
public interface MessageSender {

    /**
     * Sends text to the recipient. Returns true if Twilio accepted it, false if
     * it was skipped or failed. Must not throw: failures are logged and counted.
     */
    boolean send(String to, String text);
}

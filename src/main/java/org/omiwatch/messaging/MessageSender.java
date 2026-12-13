package org.omiwatch.messaging;

/** Sends one WhatsApp message. Twilio in production; a recorder in tests. */
public interface MessageSender {

    /** Sends text to the recipient. Must not throw: failures are logged and skipped. */
    void send(String to, String text);
}

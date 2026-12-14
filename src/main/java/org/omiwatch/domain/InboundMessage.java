package org.omiwatch.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Every Twilio MessageSid already handled. The SID is the primary key, so the
 * same message (Twilio retry or replayed request) can only be processed once.
 */
@Entity
@Table(name = "inbound_message")
public class InboundMessage {

    @Id
    private String messageSid;

    @Column(nullable = false)
    private Instant receivedAt = Instant.now();

    /** For JPA only. */
    protected InboundMessage() {
    }

    public InboundMessage(String messageSid) {
        this.messageSid = messageSid;
    }

    /** With an explicit time (tests). */
    public InboundMessage(String messageSid, Instant receivedAt) {
        this.messageSid = messageSid;
        this.receivedAt = receivedAt;
    }

    public String getMessageSid() { return messageSid; }
    public Instant getReceivedAt() { return receivedAt; }
}

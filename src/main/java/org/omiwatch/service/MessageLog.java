package org.omiwatch.service;

import org.omiwatch.domain.InboundMessage;
import org.omiwatch.repo.InboundMessageRepository;
import org.springframework.stereotype.Service;

/**
 * Remembers which Twilio MessageSids were already handled, so a retried or
 * replayed request is ignored instead of creating a second report or alert.
 * Runs inside MessageRouter's transaction: the SID row commits only if the
 * whole message is processed.
 */
@Service
public class MessageLog {

    private final InboundMessageRepository repo;

    public MessageLog(InboundMessageRepository repo) {
        this.repo = repo;
    }

    /**
     * Records the SID. Returns true the first time it is seen, false for a repeat.
     * If two copies race, the second insert fails on the primary key and its
     * transaction rolls back; the controller then sees the SID exists and sends
     * an empty reply (see WhatsAppWebhookController).
     */
    public boolean firstTime(String messageSid) {
        if (repo.existsById(messageSid)) {
            return false;
        }
        repo.saveAndFlush(new InboundMessage(messageSid));
        return true;
    }
}

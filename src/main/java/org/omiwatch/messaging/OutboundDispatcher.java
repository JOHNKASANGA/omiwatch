package org.omiwatch.messaging;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Queues outgoing messages during a transaction and sends them only after it
 * commits, on the outboundExecutor thread pool (not the webhook thread, and
 * without holding the database connection). If the transaction rolls back,
 * nothing is sent.
 */
@Component
public class OutboundDispatcher {

    private final ApplicationEventPublisher events;
    private final MessageSender sender;

    public OutboundDispatcher(ApplicationEventPublisher events, MessageSender sender) {
        this.events = events;
        this.sender = sender;
    }

    /**
     * Must be called inside a transaction: the message goes out after commit.
     * Without an active transaction the message is NOT sent.
     */
    public void queue(String to, String text) {
        events.publishEvent(new OutboundMessage(to, text));
    }

    /** Runs after the publishing transaction commits, on a sender thread. */
    @Async("outboundExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void sendAfterCommit(OutboundMessage message) {
        sender.send(message.to(), message.text());
    }
}

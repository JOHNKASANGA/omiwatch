package org.omiwatch.service;

import java.time.Clock;
import java.time.Duration;
import org.omiwatch.repo.InboundMessageRepository;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Startup clean-up: forgets MessageSids older than 30 days. Replay protection
 * only needs Twilio's retry window, and keeping fewer ids keeps less data.
 */
@Component
public class Housekeeping {

    static final Duration KEEP_SIDS = Duration.ofDays(30);

    private final InboundMessageRepository inbound;
    private final Clock clock;

    public Housekeeping(InboundMessageRepository inbound, Clock clock) {
        this.inbound = inbound;
        this.clock = clock;
    }

    /** Runs once when the app is ready. */
    @EventListener(ApplicationReadyEvent.class)
    public void pruneOldMessageIds() {
        inbound.deleteOlderThan(clock.instant().minus(KEEP_SIDS));
    }
}

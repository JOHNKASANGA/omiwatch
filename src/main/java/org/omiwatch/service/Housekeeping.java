package org.omiwatch.service;

import java.time.Clock;
import java.time.Duration;
import org.omiwatch.repo.InboundMessageRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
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
    private static final Logger log = LoggerFactory.getLogger(Housekeeping.class);

    private final InboundMessageRepository inbound;
    private final Clock clock;

    public Housekeeping(InboundMessageRepository inbound, Clock clock) {
        this.inbound = inbound;
        this.clock = clock;
    }

    /** Runs once when the app is ready. A failure is logged and never stops startup. */
    @EventListener(ApplicationReadyEvent.class)
    public void pruneOldMessageIds() {
        try {
            inbound.deleteOlderThan(clock.instant().minus(KEEP_SIDS));
        } catch (DataAccessException e) {
            log.warn("Could not prune old message ids ({}); will retry at next startup.", e.getClass().getSimpleName());
        }
    }
}

package org.omiwatch.service;

import org.omiwatch.domain.InboundMessage;
import org.omiwatch.repo.InboundMessageRepository;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

/**
 * Remembers which Twilio MessageSids were already handled, so a retried or
 * replayed request is ignored instead of creating a second report or alert.
 */
@Service
public class MessageLog {

    private final InboundMessageRepository repo;

    public MessageLog(InboundMessageRepository repo) {
        this.repo = repo;
    }

    /**
     * Records the SID. Returns true the first time it is seen, false for a repeat.
     * The primary key also catches two copies arriving at the same moment. With
     * SQLite, Hibernate reports that as a generic DataAccessException (not
     * DataIntegrityViolationException), so on any save error we re-check: if the
     * SID now exists it was a duplicate, otherwise the error is real and rethrown.
     */
    public boolean firstTime(String messageSid) {
        if (repo.existsById(messageSid)) {
            return false;
        }
        try {
            repo.saveAndFlush(new InboundMessage(messageSid));
            return true;
        } catch (DataAccessException e) {
            boolean exists;
            try {
                exists = repo.existsById(messageSid);
            } catch (DataAccessException recheck) {
                e.addSuppressed(recheck); // keep the original error visible
                throw e;
            }
            if (exists) {
                return false;
            }
            throw e;
        }
    }
}

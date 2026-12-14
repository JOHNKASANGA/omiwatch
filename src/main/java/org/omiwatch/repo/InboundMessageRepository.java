package org.omiwatch.repo;

import java.time.Instant;
import org.omiwatch.domain.InboundMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** Database access for handled MessageSids (key = the SID). */
public interface InboundMessageRepository extends JpaRepository<InboundMessage, String> {

    /** Deletes SIDs received before the cutoff (replay protection only needs recent ones). */
    @Modifying
    @Transactional
    @Query("delete from InboundMessage m where m.receivedAt < :cutoff")
    int deleteOlderThan(@Param("cutoff") Instant cutoff);
}

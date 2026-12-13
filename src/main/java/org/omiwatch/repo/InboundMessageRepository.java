package org.omiwatch.repo;

import org.omiwatch.domain.InboundMessage;
import org.springframework.data.jpa.repository.JpaRepository;

/** Database access for handled MessageSids (key = the SID). */
public interface InboundMessageRepository extends JpaRepository<InboundMessage, String> {
}

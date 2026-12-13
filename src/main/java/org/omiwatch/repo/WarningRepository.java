package org.omiwatch.repo;

import org.omiwatch.domain.Warning;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Database access for Warning rows. Spring generates the implementation. */
public interface WarningRepository extends JpaRepository<Warning, Long> {

    /** The longest-running warning for the zone still valid at the given time, if any. */
    Optional<Warning> findFirstByZoneAndValidUntilAfterOrderByValidUntilDesc(String zone, Instant now);
}

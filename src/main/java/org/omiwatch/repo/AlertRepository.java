package org.omiwatch.repo;

import org.omiwatch.domain.Alert;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Database access for Alert rows. Spring generates the implementation. */
public interface AlertRepository extends JpaRepository<Alert, Long> {

    /** Removes a phone from alerts it approved (STOP); the alert record itself stays. */
    @Modifying
    @Query("update Alert a set a.approvedBy = null where a.approvedBy = :phone")
    int clearApprover(@Param("phone") String phone);

    /** True if the zone had any alert (pending, sent or rejected) after the given time. */
    boolean existsByZoneAndCreatedAtAfter(String zone, Instant since);
}

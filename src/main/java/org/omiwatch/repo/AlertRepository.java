package org.omiwatch.repo;

import java.time.Instant;
import java.util.List;
import org.omiwatch.domain.Alert;
import org.omiwatch.domain.AlertStatus;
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

    /** Alerts with the given status, oldest first (coordinator LIST). */
    List<Alert> findByStatusOrderByIdAsc(AlertStatus status);
}

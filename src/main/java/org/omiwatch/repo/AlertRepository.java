package org.omiwatch.repo;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.omiwatch.domain.Alert;
import org.omiwatch.domain.AlertStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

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

    /** Alerts in any of the given statuses, oldest first (startup re-send). */
    List<Alert> findByStatusInOrderByIdAsc(Collection<AlertStatus> statuses);

    /**
     * Atomically moves the alert from one status to another. Returns 1 if this
     * caller won (the alert was in the expected status), 0 otherwise.
     */
    @Modifying
    @Transactional
    @Query("update Alert a set a.status = :to where a.id = :id and a.status = :from")
    int moveStatus(@Param("id") long id, @Param("from") AlertStatus from, @Param("to") AlertStatus to);

    /** Finishes a broadcast: writes only status, sentAt and recipients (never the whole row). */
    @Modifying
    @Transactional
    @Query("update Alert a set a.status = org.omiwatch.domain.AlertStatus.SENT, a.sentAt = :sentAt, "
            + "a.recipients = :recipients where a.id = :id and a.status = org.omiwatch.domain.AlertStatus.SENDING")
    int markSent(@Param("id") long id, @Param("sentAt") Instant sentAt,
                 @Param("recipients") int recipients);
}

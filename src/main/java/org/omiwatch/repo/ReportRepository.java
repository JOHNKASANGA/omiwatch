package org.omiwatch.repo;

import org.omiwatch.domain.Report;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Database access for Report rows. Spring generates the implementation. */
public interface ReportRepository extends JpaRepository<Report, Long> {

    /** Deletes every report a phone sent (used when a person sends STOP). */
    long deleteByReporterPhone(String reporterPhone);

    /** Number of different reporters who reported this zone in (since, until]. */
    @Query("select count(distinct r.reporterPhone) from Report r "
            + "where r.zone = :zone and r.createdAt > :since and r.createdAt <= :until")
    long countDistinctReporters(@Param("zone") String zone, @Param("since") Instant since,
                                @Param("until") Instant until);
}

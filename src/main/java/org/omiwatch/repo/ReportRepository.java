package org.omiwatch.repo;

import org.omiwatch.domain.Report;
import org.springframework.data.jpa.repository.JpaRepository;

/** Database access for Report rows. Spring generates the implementation. */
public interface ReportRepository extends JpaRepository<Report, Long> {
}

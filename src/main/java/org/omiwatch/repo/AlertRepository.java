package org.omiwatch.repo;

import org.omiwatch.domain.Alert;
import org.springframework.data.jpa.repository.JpaRepository;

/** Database access for Alert rows. Spring generates the implementation. */
public interface AlertRepository extends JpaRepository<Alert, Long> {
}

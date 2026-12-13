package org.omiwatch.repo;

import org.omiwatch.domain.Warning;
import org.springframework.data.jpa.repository.JpaRepository;

/** Database access for Warning rows. Spring generates the implementation. */
public interface WarningRepository extends JpaRepository<Warning, Long> {
}

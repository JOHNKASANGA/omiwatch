package org.omiwatch.repo;

import java.util.Optional;
import org.omiwatch.domain.Person;
import org.springframework.data.jpa.repository.JpaRepository;

/** Database access for Person rows. Spring generates the implementation. */
public interface PersonRepository extends JpaRepository<Person, Long> {

    /** Looks up a person by WhatsApp sender. */
    Optional<Person> findByPhone(String phone);
}

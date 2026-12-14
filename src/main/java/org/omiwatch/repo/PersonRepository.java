package org.omiwatch.repo;

import java.util.List;
import java.util.Optional;
import org.omiwatch.domain.Person;
import org.omiwatch.domain.SignupStep;
import org.springframework.data.jpa.repository.JpaRepository;

/** Database access for Person rows. Spring generates the implementation. */
public interface PersonRepository extends JpaRepository<Person, Long> {

    /** Looks up a person by WhatsApp sender. */
    Optional<Person> findByPhone(String phone);

    /** Everyone in a zone at a given signup step (DONE = alert recipients). */
    List<Person> findByZoneAndSignupStep(String zone, SignupStep step);
}

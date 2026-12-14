package org.omiwatch.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.omiwatch.config.CoordinatorProperties;
import org.omiwatch.repo.InboundMessageRepository;
import org.omiwatch.service.Housekeeping;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Slice 10 data protection: secure_delete on, old SIDs pruned, coordinator phone hidden. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:sqlite:target/test-dp-${random.uuid}.db")
class DataProtectionTest {

    @Autowired DataSource dataSource;
    @Autowired InboundMessageRepository inbound;
    @Autowired Housekeeping housekeeping;

    @Test
    void secureDeleteIsOn() {
        Integer value = new JdbcTemplate(dataSource).queryForObject("PRAGMA secure_delete", Integer.class);
        assertThat(value).isEqualTo(1);
    }

    @Test
    void oldMessageIdsArePruned() {
        String old = "SM" + UUID.randomUUID().toString().replace("-", "");
        String recent = "SM" + UUID.randomUUID().toString().replace("-", "");
        inbound.saveAndFlush(new InboundMessage(old, Instant.now().minus(Duration.ofDays(31))));
        inbound.saveAndFlush(new InboundMessage(recent, Instant.now().minus(Duration.ofDays(1))));
        housekeeping.pruneOldMessageIds();
        assertThat(inbound.existsById(old)).isFalse();
        assertThat(inbound.existsById(recent)).isTrue();
    }

    @Test
    void coordinatorPhoneHiddenInToString() {
        assertThat(new CoordinatorProperties("whatsapp:+2348012345678").toString()).doesNotContain("8012345678");
    }
}

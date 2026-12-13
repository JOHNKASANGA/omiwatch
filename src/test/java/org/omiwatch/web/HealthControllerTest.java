package org.omiwatch.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Slice 1 tests: the whole app starts against a temporary SQLite file and
 * /health answers. MockMvc calls controllers without opening a real port.
 */
@SpringBootTest
@AutoConfigureMockMvc
class HealthControllerTest {

    /** Fresh file name per run, so the file test cannot pass on a leftover file. */
    private static final Path DB = Path.of("target", "test-" + UUID.randomUUID() + ".db");

    /** Points the app at the fresh file before the Spring context starts. */
    @DynamicPropertySource
    static void dbUrl(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + DB);
    }

    @Autowired
    private MockMvc mvc;

    /** Happy path: GET /health returns 200 with body "ok". */
    @Test
    void healthReturnsOk() throws Exception {
        mvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(content().string("ok"));
    }

    /** Failure case: an unknown path is a 404, not a 500 or a stack trace. */
    @Test
    void unknownPathIs404() throws Exception {
        mvc.perform(get("/does-not-exist")).andExpect(status().isNotFound());
    }

    /** Edge case: starting the app creates the SQLite database file. */
    @Test
    void databaseFileIsCreated() {
        assertThat(Files.exists(DB)).isTrue();
    }
}

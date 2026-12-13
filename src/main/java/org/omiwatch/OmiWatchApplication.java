package org.omiwatch;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point. @SpringBootApplication tells Spring to scan this package and its
 * sub-packages (web, domain, repo, service, config) for components and start the
 * embedded web server.
 */
@SpringBootApplication
public class OmiWatchApplication {

    public static void main(String[] args) {
        SpringApplication.run(OmiWatchApplication.class, args);
    }
}

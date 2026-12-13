package org.omiwatch.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Liveness check. Returns "ok" so uptime monitors and you can confirm the app is
 * running. @RestController means each method's return value is the response body.
 */
@RestController
public class HealthController {

    /** GET /health -> "ok" (plain text, HTTP 200). */
    @GetMapping("/health")
    public String health() {
        return "ok";
    }
}

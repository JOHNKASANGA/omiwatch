package org.omiwatch.web;

import java.nio.charset.StandardCharsets;
import org.omiwatch.config.ExportProperties;
import org.omiwatch.service.CsvExporter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * GET /export/{table}.csv?token=... for people, reports, warnings, alerts or
 * summary. A wrong or missing token, an unknown table, or export switched off
 * (no EXPORT_TOKEN) all go through the same 404 error page as any unknown URL,
 * so a GET reveals nothing about the token or which tables exist. (Non-GET
 * methods get 405, which shows the route exists; accepted, see DECISIONS.)
 */
@RestController
public class ExportController {

    private final ExportProperties export;
    private final CsvExporter exporter;

    public ExportController(ExportProperties export, CsvExporter exporter) {
        this.export = export;
        this.exporter = exporter;
    }

    /**
     * The token is checked before the table name, so a caller without the token
     * cannot learn which tables exist: every failure is the same empty 404.
     */
    @GetMapping("/export/{table}.csv")
    public ResponseEntity<String> export(@PathVariable String table,
                                         @RequestParam(name = "token", required = false) String token) {
        if (!export.matches(token)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        String csv = exporter.export(table);
        if (csv == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"omiwatch-" + table + ".csv\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(csv);
    }
}

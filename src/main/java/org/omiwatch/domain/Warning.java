package org.omiwatch.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** An official forecast for a zone, entered by the coordinator. Active until validUntil. */
@Entity
@Table(name = "warning")
public class Warning {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String zone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private WarningSource source;

    @Column(nullable = false)
    private String text;

    @Column(nullable = false)
    private Instant validUntil;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    /** For JPA only. */
    protected Warning() {
    }

    public Warning(String zone, WarningSource source, String text, Instant validUntil) {
        this.zone = zone;
        this.source = source;
        this.text = text;
        this.validUntil = validUntil;
    }

    public Long getId() { return id; }
    public String getZone() { return zone; }
    public WarningSource getSource() { return source; }
    public String getText() { return text; }
    public Instant getValidUntil() { return validUntil; }
    public Instant getCreatedAt() { return createdAt; }
}

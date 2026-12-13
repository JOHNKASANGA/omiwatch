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

/** One water-level report from a reporter. The alert rule counts these per zone. */
@Entity
@Table(name = "report")
public class Report {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String reporterPhone;

    @Column(nullable = false)
    private String zone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Level level;

    /** Twilio media URL if a photo was attached; otherwise null. Max 512 (see ReportHandler). */
    @Column(length = 512)
    private String photoUrl;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    /** For JPA only. */
    protected Report() {
    }

    public Report(String reporterPhone, String zone, Level level, String photoUrl) {
        this.reporterPhone = reporterPhone;
        this.zone = zone;
        this.level = level;
        this.photoUrl = photoUrl;
    }

    public Long getId() { return id; }
    public String getReporterPhone() { return reporterPhone; }
    public String getZone() { return zone; }
    public Level getLevel() { return level; }
    public String getPhotoUrl() { return photoUrl; }
    public Instant getCreatedAt() { return createdAt; }
}

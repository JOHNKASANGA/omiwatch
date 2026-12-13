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

/** A suggested alert for one zone and what happened to it (approved/sent or rejected). */
@Entity
@Table(name = "alert")
public class Alert {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String zone;

    /** Why the rule fired, e.g. "2 reporters in 30 min" or "1 report + NIMET warning". */
    @Column(nullable = false)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AlertStatus status = AlertStatus.PENDING;

    /** Coordinator phone that approved or rejected it. */
    private String approvedBy;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    private Instant sentAt;

    /** How many residents the alert went to. */
    private Integer recipients;

    /** For JPA only. */
    protected Alert() {
    }

    /** Uses the current time; production code passes the app Clock's time instead. */
    public Alert(String zone, String reason) {
        this(zone, reason, Instant.now());
    }

    /** With an explicit time, taken from the app Clock (and set by tests). */
    public Alert(String zone, String reason, Instant createdAt) {
        this.zone = zone;
        this.reason = reason;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public String getZone() { return zone; }
    public String getReason() { return reason; }
    public AlertStatus getStatus() { return status; }
    public void setStatus(AlertStatus status) { this.status = status; }
    public String getApprovedBy() { return approvedBy; }
    public void setApprovedBy(String approvedBy) { this.approvedBy = approvedBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getSentAt() { return sentAt; }
    public void setSentAt(Instant sentAt) { this.sentAt = sentAt; }
    public Integer getRecipients() { return recipients; }
    public void setRecipients(Integer recipients) { this.recipients = recipients; }
}

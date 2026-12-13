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

/**
 * Anyone who has messaged the bot. signupStep tracks where they are in the
 * signup conversation (0 = new, then consent, language, zone; see slice 4).
 */
@Entity
@Table(name = "person")
public class Person {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** WhatsApp sender, e.g. "whatsapp:+2348000000000". Unique: one row per phone. */
    @Column(nullable = false, unique = true)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role = Role.RESIDENT;

    /** Null until chosen during signup. */
    @Enumerated(EnumType.STRING)
    private Language language;

    /** Zone id from the configured list; null until chosen. */
    private String zone;

    @Column(nullable = false)
    private int signupStep = 0;

    /** When the person agreed to have their number stored. Null = no consent yet. */
    private Instant consentAt;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    /** For JPA only. */
    protected Person() {
    }

    public Person(String phone) {
        this.phone = phone;
    }

    public Long getId() { return id; }
    public String getPhone() { return phone; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
    public Language getLanguage() { return language; }
    public void setLanguage(Language language) { this.language = language; }
    public String getZone() { return zone; }
    public void setZone(String zone) { this.zone = zone; }
    public int getSignupStep() { return signupStep; }
    public void setSignupStep(int signupStep) { this.signupStep = signupStep; }
    public Instant getConsentAt() { return consentAt; }
    public void setConsentAt(Instant consentAt) { this.consentAt = consentAt; }
    public Instant getCreatedAt() { return createdAt; }
}

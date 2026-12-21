package de.bebetter.backend.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
//KI-Log Nr. 10, 11
// Tabellen- und Spaltennamen bleiben deutsch (V2__nutzer.sql).
@Entity
@Table(name = "nutzer")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    @Column(name = "email", nullable = false, length = 255, unique = true)
    private String email;

    @Column(name = "passwort_hash", nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "rolle", nullable = false, length = 10)
    private Role role;

    @Column(name = "registriert_am", nullable = false)
    private OffsetDateTime registeredAt;

    // Vom Admin freigeschaltet: darf Trainingswochen simulieren (zum Testen der Progression)
    @Column(name = "darf_simulieren", nullable = false)
    private boolean canSimulate;

    // Fachliche Zeitverschiebung in Tagen (nur durch Simulation > 0)
    @Column(name = "zeit_versatz_tage", nullable = false)
    private int timeOffsetDays;

    // Steht im Token (Claim "ver"); erhöhen macht alle älteren Tokens des Nutzers ungültig
    @Column(name = "token_version", nullable = false)
    private int tokenVersion;

    // Vom Admin gesperrt (NULL = nicht gesperrt): keine Anmeldung, Tokens ungültig
    @Column(name = "gesperrt_am")
    private OffsetDateTime suspendedAt;

    protected User() {
        // für JPA
    }

    // Zeitpunkt wird übergeben, damit Tests mit einer festen Uhr (Clock) arbeiten können
    public User(String name, String email, String passwordHash, Role role, OffsetDateTime registeredAt) {
        this.name = name;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.registeredAt = registeredAt;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public Role getRole() { return role; }
    public OffsetDateTime getRegisteredAt() { return registeredAt; }
    public void setName(String name) { this.name = name; }
    public void setEmail(String email) { this.email = email; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public boolean isAdmin() { return role == Role.ADMIN; }
    public boolean isCanSimulate() { return canSimulate; }
    public void setCanSimulate(boolean canSimulate) { this.canSimulate = canSimulate; }
    public int getTimeOffsetDays() { return timeOffsetDays; }
    public void setTimeOffsetDays(int timeOffsetDays) { this.timeOffsetDays = timeOffsetDays; }
    public int getTokenVersion() { return tokenVersion; }
    /** Meldet den Nutzer auf allen Geräten ab (alle bisher ausgestellten Tokens werden ungültig). */
    public void revokeTokens() { this.tokenVersion++; }
    public boolean isSuspended() { return suspendedAt != null; }
    public void suspend(OffsetDateTime at) { this.suspendedAt = at; revokeTokens(); }
    public void unsuspend() { this.suspendedAt = null; }
}
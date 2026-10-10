package com.airexon.trainertrack.audit;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

/**
 * One administrator (or system) change. Actor and target names are copied at the time, so the history
 * still reads correctly after people or branches are renamed. Immutable once written.
 */
@Entity
@Table(name = "admin_audit")
public class AdminAudit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Null for system jobs (auto-close, retention). */
    @Column(name = "actor_id", updatable = false)
    private Long actorId;

    @Column(name = "actor_name", length = 120, updatable = false)
    private String actorName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40, updatable = false)
    private AuditAction action;

    @Column(name = "target_type", nullable = false, length = 20, updatable = false)
    private String targetType;

    @Column(name = "target_id", updatable = false)
    private Long targetId;

    @Column(name = "target_label", length = 200, updatable = false)
    private String targetLabel;

    @Column(length = 1000, updatable = false)
    private String details;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AdminAudit() {
    }

    public AdminAudit(Long actorId, String actorName, AuditAction action, String targetType, Long targetId,
            String targetLabel, String details) {
        this.actorId = actorId;
        this.actorName = cut(actorName, 120);
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
        this.targetLabel = cut(targetLabel, 200);
        this.details = cut(details, 1000);
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getActorId() { return actorId; }
    public String getActorName() { return actorName; }
    public AuditAction getAction() { return action; }
    public String getTargetType() { return targetType; }
    public Long getTargetId() { return targetId; }
    public String getTargetLabel() { return targetLabel; }
    public String getDetails() { return details; }
    public Instant getCreatedAt() { return createdAt; }
}

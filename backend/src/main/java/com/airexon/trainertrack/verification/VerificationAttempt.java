package com.airexon.trainertrack.verification;

import java.time.Instant;

import com.airexon.trainertrack.branch.Branch;
import com.airexon.trainertrack.session.TrainingSession;
import com.airexon.trainertrack.user.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

/** Audit record of every GPS/QR check, successful or not, for administrator review. */
@Entity
@Table(name = "verification_attempts")
public class VerificationAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trainer_id", nullable = false)
    private User trainer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branch;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id")
    private TrainingSession session;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private VerificationType type;

    @Column(nullable = false)
    private boolean success;

    private Double latitude;

    private Double longitude;

    @Column(name = "accuracy_m")
    private Double accuracyM;

    @Column(name = "distance_m")
    private Double distanceM;

    @Enumerated(EnumType.STRING)
    @Column(name = "failure_reason", length = 40)
    private VerificationFailure failureReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected VerificationAttempt() {
    }

    public VerificationAttempt(User trainer, Branch branch, VerificationType type, boolean success, Double latitude,
            Double longitude, Double accuracyM, Double distanceM, VerificationFailure failureReason) {
        this.trainer = trainer;
        this.branch = branch;
        this.type = type;
        this.success = success;
        this.latitude = latitude;
        this.longitude = longitude;
        this.accuracyM = accuracyM;
        this.distanceM = distanceM;
        this.failureReason = failureReason;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public void attachTo(TrainingSession session) {
        this.session = session;
    }

    public Long getId() { return id; }
    public User getTrainer() { return trainer; }
    public Branch getBranch() { return branch; }
    public TrainingSession getSession() { return session; }
    public VerificationType getType() { return type; }
    public boolean isSuccess() { return success; }
    public Double getLatitude() { return latitude; }
    public Double getLongitude() { return longitude; }
    public Double getAccuracyM() { return accuracyM; }
    public Double getDistanceM() { return distanceM; }
    public VerificationFailure getFailureReason() { return failureReason; }
    public Instant getCreatedAt() { return createdAt; }
}

package com.airexon.trainertrack.session;

import java.time.Duration;
import java.time.Instant;

import com.airexon.trainertrack.branch.Branch;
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
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "training_sessions")
public class TrainingSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trainer_id", nullable = false)
    private User trainer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "branch_id", nullable = false)
    private Branch branch;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SessionStatus status;

    @Column(length = 200)
    private String topic;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "duration_seconds")
    private Long durationSeconds;

    @Column(name = "start_latitude", nullable = false)
    private double startLatitude;

    @Column(name = "start_longitude", nullable = false)
    private double startLongitude;

    @Column(name = "start_accuracy_m")
    private Double startAccuracyM;

    @Column(name = "start_distance_m", nullable = false)
    private double startDistanceM;

    @Column(name = "end_latitude")
    private Double endLatitude;

    @Column(name = "end_longitude")
    private Double endLongitude;

    @Column(name = "end_accuracy_m")
    private Double endAccuracyM;

    @Column(name = "end_distance_m")
    private Double endDistanceM;

    @Column(name = "end_within_radius")
    private Boolean endWithinRadius;

    @Enumerated(EnumType.STRING)
    @Column(name = "end_reason", length = 30)
    private EndReason endReason;

    @Column(nullable = false)
    private boolean flagged;

    /** True once retention has wiped the raw coordinates (distances and results are kept). */
    @Column(name = "location_erased", nullable = false)
    private boolean locationErased;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "flag_reason", length = 255)
    private String flagReason;

    @Column(name = "start_face_distance")
    private Double startFaceDistance;

    @Column(name = "end_face_distance")
    private Double endFaceDistance;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_status", nullable = false, length = 20)
    private ReviewStatus reviewStatus = ReviewStatus.PENDING;

    @Column(name = "review_note", length = 200)
    private String reviewNote;

    protected TrainingSession() {
    }

    public TrainingSession(User trainer, Branch branch, String topic, Instant startedAt, double startLatitude,
            double startLongitude, Double startAccuracyM, double startDistanceM) {
        this.trainer = trainer;
        this.branch = branch;
        this.topic = topic;
        this.status = SessionStatus.ACTIVE;
        this.startedAt = startedAt;
        this.startLatitude = startLatitude;
        this.startLongitude = startLongitude;
        this.startAccuracyM = startAccuracyM;
        this.startDistanceM = startDistanceM;
    }

    /** Marks the session completed. End-location fields may be null when the device gave no fix. */
    public void complete(Instant endedAt, EndReason reason, Double lat, Double lng, Double accuracy, Double distance,
            Boolean withinRadius) {
        this.status = SessionStatus.COMPLETED;
        this.endedAt = endedAt;
        this.endReason = reason;
        this.durationSeconds = Math.max(0, Duration.between(startedAt, endedAt).getSeconds());
        this.endLatitude = lat;
        this.endLongitude = lng;
        this.endAccuracyM = accuracy;
        this.endDistanceM = distance;
        this.endWithinRadius = withinRadius;
    }

    public void recordFace(boolean atStart, double distance) {
        if (atStart) {
            startFaceDistance = distance;
        } else {
            endFaceDistance = distance;
        }
    }

    public Double getStartFaceDistance() { return startFaceDistance; }
    public Double getEndFaceDistance() { return endFaceDistance; }

    public void flag(String reason) {
        this.flagged = true;
        this.flagReason = flagReason == null ? reason : flagReason + "; " + reason;
    }

    public void review(ReviewStatus status, String note) {
        this.reviewStatus = status;
        this.reviewNote = note;
    }

    public Long getId() { return id; }
    public User getTrainer() { return trainer; }
    public Branch getBranch() { return branch; }
    public SessionStatus getStatus() { return status; }
    public String getTopic() { return topic; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getEndedAt() { return endedAt; }
    public Long getDurationSeconds() { return durationSeconds; }
    public double getStartLatitude() { return startLatitude; }
    public double getStartLongitude() { return startLongitude; }
    public Double getStartAccuracyM() { return startAccuracyM; }
    public double getStartDistanceM() { return startDistanceM; }
    public Double getEndLatitude() { return endLatitude; }
    public Double getEndLongitude() { return endLongitude; }
    public Double getEndAccuracyM() { return endAccuracyM; }
    public Double getEndDistanceM() { return endDistanceM; }
    public Boolean getEndWithinRadius() { return endWithinRadius; }
    public EndReason getEndReason() { return endReason; }
    public boolean isFlagged() {
        return reviewStatus == ReviewStatus.FLAGGED || (flagged && reviewStatus == ReviewStatus.PENDING);
    }
    public String getFlagReason() { return flagReason; }
    public boolean isLocationErased() { return locationErased; }
    public ReviewStatus getReviewStatus() { return reviewStatus; }
    public String getReviewNote() { return reviewNote; }
}

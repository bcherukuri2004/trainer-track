package com.airexon.trainertrack.assignment;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import com.airexon.trainertrack.branch.Branch;
import com.airexon.trainertrack.session.TrainingSession;
import com.airexon.trainertrack.user.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** "Go to this branch on this day": set by an admin, fulfilled when the trainer clocks in there. */
@Entity
@Table(name = "assignments")
public class Assignment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trainer_id", nullable = false)
    private User trainer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "branch_id", nullable = false)
    private Branch branch;

    @Column(name = "assign_date", nullable = false)
    private LocalDate date;

    @Column(name = "start_time")
    private LocalTime startTime;

    @Column(length = 200)
    private String topic;

    @Column(length = 500)
    private String notes;

    /** Set when the trainer clocks in at this branch on this day. */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id", unique = true)
    private TrainingSession session;

    @Column(name = "created_by", updatable = false)
    private Long createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected Assignment() {
    }

    public Assignment(User trainer, Branch branch, LocalDate date, LocalTime startTime, String topic, String notes,
            Long createdBy) {
        this.trainer = trainer;
        this.branch = branch;
        this.date = date;
        this.startTime = startTime;
        this.topic = topic;
        this.notes = notes;
        this.createdBy = createdBy;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public void reschedule(User trainer, Branch branch, LocalDate date, LocalTime startTime, String topic, String notes) {
        this.trainer = trainer;
        this.branch = branch;
        this.date = date;
        this.startTime = startTime;
        this.topic = topic;
        this.notes = notes;
    }

    public void fulfil(TrainingSession s) {
        this.session = s;
    }

    public boolean isFulfilled() {
        return session != null;
    }

    public Long getId() { return id; }
    public User getTrainer() { return trainer; }
    public Branch getBranch() { return branch; }
    public LocalDate getDate() { return date; }
    public LocalTime getStartTime() { return startTime; }
    public String getTopic() { return topic; }
    public String getNotes() { return notes; }
    public TrainingSession getSession() { return session; }
    public Long getCreatedBy() { return createdBy; }
}

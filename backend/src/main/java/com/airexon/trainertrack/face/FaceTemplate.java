package com.airexon.trainertrack.face;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A trainer's enrolled face fingerprint (128 numbers). Never sent back to any client. */
@Entity
@Table(name = "face_templates")
public class FaceTemplate {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(nullable = false, length = 4000)
    private String descriptor;

    @Column(name = "consent_at", nullable = false)
    private Instant consentAt;

    @Column(name = "enrolled_at", nullable = false)
    private Instant enrolledAt;

    protected FaceTemplate() {
    }

    public FaceTemplate(Long userId, String descriptor, Instant at) {
        this.userId = userId;
        this.descriptor = descriptor;
        this.consentAt = at;
        this.enrolledAt = at;
    }

    public Long getUserId() { return userId; }
    public String getDescriptor() { return descriptor; }
    public Instant getEnrolledAt() { return enrolledAt; }
}

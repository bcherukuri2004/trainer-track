-- Face attendance: one face "fingerprint" (128 numbers from the phone, never the photo) per trainer who consented.
CREATE TABLE face_templates (
    user_id      BIGINT        NOT NULL,
    descriptor   VARCHAR(4000) NOT NULL,
    consent_at   DATETIME(6)   NOT NULL,
    enrolled_at  DATETIME(6)   NOT NULL,
    PRIMARY KEY (user_id),
    CONSTRAINT fk_face_user FOREIGN KEY (user_id) REFERENCES users (id)
);
-- How close the face was to the enrolled one at clock-in / clock-out (lower = more alike; null = no face check).
ALTER TABLE training_sessions ADD COLUMN start_face_distance DOUBLE;
ALTER TABLE training_sessions ADD COLUMN end_face_distance DOUBLE;

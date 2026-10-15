ALTER TABLE training_sessions
    ADD COLUMN review_status VARCHAR(20) NOT NULL DEFAULT 'PENDING';

ALTER TABLE training_sessions
    ADD COLUMN review_note VARCHAR(200);

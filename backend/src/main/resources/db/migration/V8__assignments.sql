-- Admin-scheduled assignments: which branch a trainer should go to on a given day.
CREATE TABLE assignments (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    trainer_id   BIGINT       NOT NULL,
    branch_id    BIGINT       NOT NULL,
    assign_date  DATE         NOT NULL,
    start_time   TIME,
    topic        VARCHAR(200),
    notes        VARCHAR(500),
    session_id   BIGINT,
    created_by   BIGINT,
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,
    version      BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT fk_assign_trainer FOREIGN KEY (trainer_id) REFERENCES users (id),
    CONSTRAINT fk_assign_branch FOREIGN KEY (branch_id) REFERENCES branches (id),
    CONSTRAINT fk_assign_session FOREIGN KEY (session_id) REFERENCES training_sessions (id),
    CONSTRAINT uk_assign_session UNIQUE (session_id)
);
CREATE INDEX idx_assign_trainer_date ON assignments (trainer_id, assign_date);
CREATE INDEX idx_assign_date ON assignments (assign_date);

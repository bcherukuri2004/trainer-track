-- TrainerTrack initial schema. All timestamps are stored in UTC.

CREATE TABLE users (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    full_name       VARCHAR(120) NOT NULL,
    email           VARCHAR(160) NOT NULL,
    phone           VARCHAR(30),
    password_hash   VARCHAR(100) NOT NULL,
    role            VARCHAR(20)  NOT NULL,
    active          BOOLEAN      NOT NULL,
    token_version   INT          NOT NULL DEFAULT 0,
    last_login_at   DATETIME(6),
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email)
);

CREATE TABLE branches (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    code             VARCHAR(30)  NOT NULL,
    name             VARCHAR(120) NOT NULL,
    address          VARCHAR(255),
    latitude         DOUBLE       NOT NULL,
    longitude        DOUBLE       NOT NULL,
    radius_meters    INT          NOT NULL,
    qr_token         VARCHAR(64)  NOT NULL,
    qr_generated_at  DATETIME(6)  NOT NULL,
    active           BOOLEAN      NOT NULL,
    created_at       DATETIME(6)  NOT NULL,
    updated_at       DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_branches_code UNIQUE (code),
    CONSTRAINT uk_branches_qr_token UNIQUE (qr_token)
);

CREATE TABLE training_sessions (
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    trainer_id         BIGINT       NOT NULL,
    branch_id          BIGINT       NOT NULL,
    status             VARCHAR(20)  NOT NULL,
    topic              VARCHAR(200),
    started_at         DATETIME(6)  NOT NULL,
    ended_at           DATETIME(6),
    duration_seconds   BIGINT,
    start_latitude     DOUBLE       NOT NULL,
    start_longitude    DOUBLE       NOT NULL,
    start_accuracy_m   DOUBLE,
    start_distance_m   DOUBLE       NOT NULL,
    end_latitude       DOUBLE,
    end_longitude      DOUBLE,
    end_accuracy_m     DOUBLE,
    end_distance_m     DOUBLE,
    end_within_radius  BOOLEAN,
    end_reason         VARCHAR(30),
    flagged            BOOLEAN      NOT NULL DEFAULT FALSE,
    flag_reason        VARCHAR(255),
    PRIMARY KEY (id),
    CONSTRAINT fk_sessions_trainer FOREIGN KEY (trainer_id) REFERENCES users (id),
    CONSTRAINT fk_sessions_branch FOREIGN KEY (branch_id) REFERENCES branches (id)
);
CREATE INDEX idx_sessions_trainer_status ON training_sessions (trainer_id, status);
CREATE INDEX idx_sessions_branch ON training_sessions (branch_id);
CREATE INDEX idx_sessions_started_at ON training_sessions (started_at);
CREATE INDEX idx_sessions_status ON training_sessions (status);

CREATE TABLE verification_attempts (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    trainer_id      BIGINT       NOT NULL,
    branch_id       BIGINT,
    session_id      BIGINT,
    type            VARCHAR(20)  NOT NULL,
    success         BOOLEAN      NOT NULL,
    latitude        DOUBLE,
    longitude       DOUBLE,
    accuracy_m      DOUBLE,
    distance_m      DOUBLE,
    failure_reason  VARCHAR(40),
    created_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_verif_trainer FOREIGN KEY (trainer_id) REFERENCES users (id),
    CONSTRAINT fk_verif_branch FOREIGN KEY (branch_id) REFERENCES branches (id),
    CONSTRAINT fk_verif_session FOREIGN KEY (session_id) REFERENCES training_sessions (id)
);
CREATE INDEX idx_verif_created_at ON verification_attempts (created_at);
CREATE INDEX idx_verif_trainer ON verification_attempts (trainer_id);
CREATE INDEX idx_verif_branch ON verification_attempts (branch_id);

CREATE TABLE auth_events (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    user_id     BIGINT,
    email       VARCHAR(160) NOT NULL,
    type        VARCHAR(20)  NOT NULL,
    ip_address  VARCHAR(64),
    user_agent  VARCHAR(255),
    created_at  DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_auth_events_user FOREIGN KEY (user_id) REFERENCES users (id)
);
CREATE INDEX idx_auth_events_created_at ON auth_events (created_at);
CREATE INDEX idx_auth_events_user ON auth_events (user_id);

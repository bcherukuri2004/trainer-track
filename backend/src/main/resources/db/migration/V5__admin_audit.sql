-- Append-only history of administrator (and system) changes. Nothing in the app updates or deletes rows.
CREATE TABLE admin_audit (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    actor_id     BIGINT,
    actor_name   VARCHAR(120),
    action       VARCHAR(40)  NOT NULL,
    target_type  VARCHAR(20)  NOT NULL,
    target_id    BIGINT,
    target_label VARCHAR(200),
    details      VARCHAR(1000),
    created_at   DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_audit_actor FOREIGN KEY (actor_id) REFERENCES users (id)
);
CREATE INDEX idx_audit_created_at ON admin_audit (created_at);
CREATE INDEX idx_audit_actor ON admin_audit (actor_id);
CREATE INDEX idx_audit_target ON admin_audit (target_type, target_id);

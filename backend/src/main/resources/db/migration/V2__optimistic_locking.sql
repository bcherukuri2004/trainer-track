-- Optimistic locking: concurrent edits to the same user or session can no longer silently overwrite each other.
ALTER TABLE users ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE training_sessions ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

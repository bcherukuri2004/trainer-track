-- Marks sessions whose raw GPS coordinates were removed by the retention job.
ALTER TABLE training_sessions ADD COLUMN location_erased BOOLEAN NOT NULL DEFAULT FALSE;

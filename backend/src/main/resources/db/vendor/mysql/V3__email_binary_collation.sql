-- MySQL only. With an accent-insensitive collation 'ádmin@x' would match 'admin@x', letting an attacker
-- dodge the per-email login lockout with spelling variants. Emails are stored lower-cased, so compare bytes.
ALTER TABLE users MODIFY email VARCHAR(160) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL;

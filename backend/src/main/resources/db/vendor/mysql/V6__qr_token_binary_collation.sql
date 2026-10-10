-- MySQL only. QR secrets are case-sensitive; compare them byte for byte (the default collation ignored case,
-- so an upper-cased token could look up a branch, slightly weakening the secret).
ALTER TABLE branches MODIFY qr_token VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL;

-- V25: User avatars stored in separate BYTEA table so normal Users queries never load binary image bytes.
-- Idempotent migration.

BEGIN;

CREATE TABLE IF NOT EXISTS "User_Avatars" (
    "UserID"      INT PRIMARY KEY REFERENCES "Users"("UserID"),
    "ImageData"   BYTEA NOT NULL,
    "ContentType" VARCHAR(50) NOT NULL,
    "UpdatedAt"   TIMESTAMP NOT NULL DEFAULT LOCALTIMESTAMP
);

COMMIT;

-- V24: Counselor ratings (1-5 stars + optional comment) for completed appointments, closed normal support requests, and non-false closed SOS events.
-- Idempotent migration.

BEGIN;

CREATE TABLE IF NOT EXISTS "Counselor_Ratings" (
    "RatingID"    SERIAL PRIMARY KEY,
    "StudentID"   INT NOT NULL REFERENCES "Students"("StudentID"),
    "CounselorID" INT NOT NULL REFERENCES "Counselors"("CounselorID"),
    "TargetType"  VARCHAR(30) NOT NULL CHECK ("TargetType" IN ('APPOINTMENT', 'SUPPORT_REQUEST', 'SOS')),
    "TargetID"    INT NOT NULL,
    "Stars"       INT NOT NULL CHECK ("Stars" BETWEEN 1 AND 5),
    "Comment"     TEXT,
    "CreatedAt"   TIMESTAMP NOT NULL DEFAULT LOCALTIMESTAMP,
    "UpdatedAt"   TIMESTAMP,
    "DeletedAt"   TIMESTAMP
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_counselor_rating_student_target
    ON "Counselor_Ratings" ("StudentID", "TargetType", "TargetID")
    WHERE "DeletedAt" IS NULL;

CREATE INDEX IF NOT EXISTS idx_counselor_ratings_counselor
    ON "Counselor_Ratings" ("CounselorID", "CreatedAt" DESC)
    WHERE "DeletedAt" IS NULL;

COMMIT;

-- V22: Ensure strictly at most 1 active survey globally and allow recreating soft-deleted (Title, Version).
-- Idempotent migration.

BEGIN;

WITH keep AS (
    SELECT "SurveyID"
    FROM "Surveys"
    WHERE "IsActiveVersion" = true AND "DeletedAt" IS NULL
    ORDER BY "CreatedAt" DESC, "SurveyID" DESC
    LIMIT 1
)
UPDATE "Surveys"
SET "IsActiveVersion" = false
WHERE "IsActiveVersion" = true
  AND "DeletedAt" IS NULL
  AND "SurveyID" NOT IN (SELECT "SurveyID" FROM keep);

ALTER TABLE "Surveys" DROP CONSTRAINT IF EXISTS uq_survey_title_version;
ALTER TABLE "Surveys" DROP CONSTRAINT IF EXISTS uk_surveys_title_version;
DROP INDEX IF EXISTS uq_survey_title_version;

CREATE UNIQUE INDEX IF NOT EXISTS uq_survey_title_version_active
    ON "Surveys" ("Title", "Version")
    WHERE "DeletedAt" IS NULL;

DROP INDEX IF EXISTS uq_survey_one_active;

CREATE UNIQUE INDEX IF NOT EXISTS uq_survey_single_active
    ON "Surveys" ((1))
    WHERE ("IsActiveVersion" = true AND "DeletedAt" IS NULL);

COMMIT;

-- Mã OTP xác minh email trường khi sinh viên đăng ký (US01, FR-01).
-- Chạy thủ công vì ddl-auto = none.
CREATE TABLE IF NOT EXISTS "Email_Verifications" (
    "VerificationID" SERIAL PRIMARY KEY,
    "UserID"         INT          NOT NULL REFERENCES "Users" ("UserID"),
    "Email"          VARCHAR(255) NOT NULL,
    "CodeHash"       VARCHAR(255) NOT NULL,
    "ExpiresAt"      TIMESTAMP    NOT NULL,
    "Attempts"       INT          NOT NULL DEFAULT 0 CHECK ("Attempts" >= 0),
    "VerifiedAt"     TIMESTAMP,
    "CreatedAt"      TIMESTAMP    NOT NULL DEFAULT LOCALTIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_email_verifications_user ON "Email_Verifications" ("UserID");

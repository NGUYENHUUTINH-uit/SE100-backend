-- Mã OTP và reset token dùng một lần cho luồng Quên mật khẩu sinh viên qua SMTP.
-- Chạy thủ công vì ddl-auto = none.
CREATE TABLE IF NOT EXISTS "Password_Reset_Verifications" (
    "ResetID"             SERIAL PRIMARY KEY,
    "UserID"              INT          NOT NULL REFERENCES "Users" ("UserID"),
    "Email"               VARCHAR(255) NOT NULL,
    "CodeHash"            VARCHAR(255) NOT NULL,
    "ExpiresAt"           TIMESTAMP    NOT NULL,
    "Attempts"            INT          NOT NULL DEFAULT 0 CHECK ("Attempts" >= 0),
    "VerifiedAt"          TIMESTAMP,
    "ResetTokenHash"      VARCHAR(64),
    "ResetTokenExpiresAt" TIMESTAMP,
    "ConsumedAt"          TIMESTAMP,
    "CreatedAt"           TIMESTAMP    NOT NULL DEFAULT LOCALTIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_password_reset_verifications_user
    ON "Password_Reset_Verifications" ("UserID");

CREATE UNIQUE INDEX IF NOT EXISTS uq_password_reset_verifications_token_hash
    ON "Password_Reset_Verifications" ("ResetTokenHash")
    WHERE "ResetTokenHash" IS NOT NULL;

-- Bảng refresh token cho luồng đăng nhập (chạy thủ công vì ddl-auto = none)
CREATE TABLE IF NOT EXISTS "Refresh_Tokens" (
    "TokenID"           SERIAL PRIMARY KEY,
    "UserID"            INT          NOT NULL REFERENCES "Users" ("UserID"),
    "TokenHash"         VARCHAR(64)  NOT NULL UNIQUE,
    "ExpiresAt"         TIMESTAMP    NOT NULL,
    "RevokedAt"         TIMESTAMP,
    "ReplacedByTokenID" INT REFERENCES "Refresh_Tokens" ("TokenID"),
    "CreatedAt"         TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_refresh_tokens_user ON "Refresh_Tokens" ("UserID");

-- Loại bỏ hậu tố "(Dữ liệu mẫu tham khảo)" còn sót trong ScoringRules của các bảng khảo sát đã khởi tạo (P2.6).
-- Idempotent: chỉ cập nhật những bản ghi có chứa hậu tố cũ và giữ nguyên trigger khóa phiên bản đã duyệt.

BEGIN;

ALTER TABLE "Surveys" DISABLE TRIGGER trg_survey_locked;

UPDATE "Surveys"
SET "ScoringRules" = REPLACE("ScoringRules"::text, ' (Dữ liệu mẫu tham khảo)', '')::jsonb,
    "UpdatedAt" = NOW()
WHERE "ScoringRules"::text LIKE '%(Dữ liệu mẫu tham khảo)%';

ALTER TABLE "Surveys" ENABLE TRIGGER trg_survey_locked;

COMMIT;

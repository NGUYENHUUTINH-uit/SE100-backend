-- V10: Create Surveys and Survey_Results tables if not exists, and seed initial approved survey (SE1-24)

CREATE TABLE IF NOT EXISTS "Surveys" (
    "SurveyID" SERIAL PRIMARY KEY,
    "Title" VARCHAR(255) NOT NULL,
    "Source" VARCHAR(255),
    "Version" VARCHAR(20) NOT NULL,
    "Questions" JSONB,
    "ScoringRules" JSONB,
    "CreatedBy" INT NOT NULL REFERENCES "Users"("UserID"),
    "IsApproved" BOOLEAN NOT NULL DEFAULT FALSE,
    "ApprovedBy" INT REFERENCES "Counselors"("CounselorID"),
    "ApprovedAt" TIMESTAMP,
    "IsActiveVersion" BOOLEAN NOT NULL DEFAULT FALSE,
    "CreatedAt" TIMESTAMP NOT NULL DEFAULT NOW(),
    "UpdatedAt" TIMESTAMP,
    "DeletedAt" TIMESTAMP,
    CONSTRAINT uk_surveys_title_version UNIQUE ("Title", "Version")
);

CREATE TABLE IF NOT EXISTS "Survey_Results" (
    "ResultID" SERIAL PRIMARY KEY,
    "StudentID" INT NOT NULL REFERENCES "Students"("StudentID"),
    "SurveyID" INT NOT NULL REFERENCES "Surveys"("SurveyID"),
    "Score" DOUBLE PRECISION,
    "ResponsesJSON" JSONB,
    "Status" VARCHAR(50) NOT NULL,
    "CreatedAt" TIMESTAMP NOT NULL DEFAULT NOW(),
    "UpdatedAt" TIMESTAMP,
    "DeletedAt" TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_surveys_active_approved ON "Surveys"("IsActiveVersion", "IsApproved");
CREATE INDEX IF NOT EXISTS idx_survey_results_student ON "Survey_Results"("StudentID");

-- Seed sample survey if not already existing (chỉ đánh dấu đã duyệt khi đã có Counselor để thỏa ck_survey_approval)
INSERT INTO "Surveys" (
    "Title", "Source", "Version", "Questions", "ScoringRules",
    "CreatedBy", "IsApproved", "ApprovedBy", "ApprovedAt", "IsActiveVersion", "CreatedAt", "UpdatedAt"
)
SELECT 
    'Khảo sát sàng lọc căng thẳng học đường',
    'Bộ công cụ khảo sát sức khỏe tâm lý sinh viên ĐHQG-HCM',
    'v1.0',
    '[
        {
            "id": "q1",
            "order": 1,
            "content": "Trong 2 tuần qua, bạn có thường cảm thấy khó tập trung khi học tập không?",
            "isRequired": true,
            "options": [
                {"id": "q1_0", "text": "Không bao giờ", "score": 0},
                {"id": "q1_1", "text": "Hiếm khi (vài ngày)", "score": 1},
                {"id": "q1_2", "text": "Hơn một nửa số ngày", "score": 2},
                {"id": "q1_3", "text": "Gần như mỗi ngày", "score": 3}
            ]
        },
        {
            "id": "q2",
            "order": 2,
            "content": "Trong 2 tuần qua, bạn có cảm thấy lo lắng, căng thẳng hoặc bồn chồn không?",
            "isRequired": true,
            "options": [
                {"id": "q2_0", "text": "Không bao giờ", "score": 0},
                {"id": "q2_1", "text": "Hiếm khi (vài ngày)", "score": 1},
                {"id": "q2_2", "text": "Hơn một nửa số ngày", "score": 2},
                {"id": "q2_3", "text": "Gần như mỗi ngày", "score": 3}
            ]
        },
        {
            "id": "q3",
            "order": 3,
            "content": "Trong 2 tuần qua, bạn có cảm thấy mệt mỏi hoặc thiếu năng lượng sinh hoạt không?",
            "isRequired": true,
            "options": [
                {"id": "q3_0", "text": "Không bao giờ", "score": 0},
                {"id": "q3_1", "text": "Hiếm khi (vài ngày)", "score": 1},
                {"id": "q3_2", "text": "Hơn một nửa số ngày", "score": 2},
                {"id": "q3_3", "text": "Gần như mỗi ngày", "score": 3}
            ]
        },
        {
            "id": "q4",
            "order": 4,
            "content": "Trong 2 tuần qua, bạn có gặp khó khăn trong việc ngủ ngon giấc hoặc thức giấc giữa đêm?",
            "isRequired": true,
            "options": [
                {"id": "q4_0", "text": "Không bao giờ", "score": 0},
                {"id": "q4_1", "text": "Hiếm khi (vài ngày)", "score": 1},
                {"id": "q4_2", "text": "Hơn một nửa số ngày", "score": 2},
                {"id": "q4_3", "text": "Gần như mỗi ngày", "score": 3}
            ]
        },
        {
            "id": "q5",
            "order": 5,
            "content": "Trong 2 tuần qua, bạn có cảm thấy áp lực lớn từ các kỳ thi hoặc bài tập nhóm?",
            "isRequired": true,
            "options": [
                {"id": "q5_0", "text": "Không bao giờ", "score": 0},
                {"id": "q5_1", "text": "Hiếm khi (vài ngày)", "score": 1},
                {"id": "q5_2", "text": "Hơn một nửa số ngày", "score": 2},
                {"id": "q5_3", "text": "Gần như mỗi ngày", "score": 3}
            ]
        }
    ]'::jsonb,
    '{
        "maxScore": 15,
        "thresholds": [
            {
                "minScore": 0,
                "maxScore": 4,
                "level": "Bình thường",
                "description": "Mức độ ghi nhận: Bình thường (Dữ liệu mẫu tham khảo)",
                "recommendation": "Tiếp tục duy trì lối sống lành mạnh và chế độ học tập cân bằng."
            },
            {
                "minScore": 5,
                "maxScore": 9,
                "level": "Căng thẳng nhẹ",
                "description": "Mức độ ghi nhận: Căng thẳng nhẹ (Dữ liệu mẫu tham khảo)",
                "recommendation": "Nên chú ý nghỉ ngơi, tham gia các hoạt động thư giãn hoặc trao đổi với chuyên viên nếu cần."
            },
            {
                "minScore": 10,
                "maxScore": 15,
                "level": "Cần chú ý theo dõi",
                "description": "Mức độ ghi nhận: Cần chú ý theo dõi (Dữ liệu mẫu tham khảo)",
                "recommendation": "Khuyến khích đặt lịch hẹn tham vấn với chuyên viên tâm lý để được hỗ trợ định hướng."
            }
        ]
    }'::jsonb,
    COALESCE(
        (SELECT "UserID" FROM "Users" WHERE "Role"::text IN ('ADMIN', 'COUNSELOR') ORDER BY "UserID" LIMIT 1),
        (SELECT "UserID" FROM "Users" ORDER BY "UserID" LIMIT 1)
    ),
    ((SELECT "CounselorID" FROM "Counselors" ORDER BY "CounselorID" LIMIT 1) IS NOT NULL),
    (SELECT "CounselorID" FROM "Counselors" ORDER BY "CounselorID" LIMIT 1),
    CASE WHEN (SELECT "CounselorID" FROM "Counselors" ORDER BY "CounselorID" LIMIT 1) IS NOT NULL THEN NOW() ELSE NULL END,
    ((SELECT "CounselorID" FROM "Counselors" ORDER BY "CounselorID" LIMIT 1) IS NOT NULL),
    NOW(),
    NOW()
WHERE NOT EXISTS (
    SELECT 1 FROM "Surveys" WHERE "Title" = 'Khảo sát sàng lọc căng thẳng học đường' AND "Version" = 'v1.0'
)
AND EXISTS (SELECT 1 FROM "Users");

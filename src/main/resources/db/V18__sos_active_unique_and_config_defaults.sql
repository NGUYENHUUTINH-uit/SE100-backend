-- Đảm bảo cấu hình hệ thống mặc định (ConfigID = 1) và chặn tạo 2 SOS đang mở cho cùng 1 sinh viên khi có request đồng thời.
-- Idempotent: an toàn khi chạy nhiều lần trên PostgreSQL / Neon.

INSERT INTO "System_Config" (
    "ConfigID",
    "NotiMethod",
    "SessionDurationMinutes",
    "BackupEscalationMinutes",
    "OverdueMinutes",
    "ContactResponseDeadlineMinutes",
    "MinAggregationThreshold"
)
VALUES (1, 'PUSH', 50, 3, 8, 15, 5)
ON CONFLICT ("ConfigID") DO NOTHING;

CREATE UNIQUE INDEX IF NOT EXISTS uq_req_student_active_sos
    ON "Support_Requests" ("StudentID")
    WHERE "Source" = 'STUDENT_SOS'
      AND "Status" IN ('PENDING', 'ACKNOWLEDGED', 'IN_PROGRESS', 'NEED_RECONTACT', 'OVERDUE')
      AND "DeletedAt" IS NULL;

-- Chỉ mục UNIQUE chống tạo trùng cảnh báo khẩn cấp cho cùng 1 sự kiện SOS và 1 người liên hệ (SE1-72).
-- Lưu ý: KHÔNG tự động chạy bởi app; chạy thủ công trên Neon DB sau khi kiểm tra không có dữ liệu trùng.

CREATE UNIQUE INDEX IF NOT EXISTS uq_emergency_alerts_request_contact
    ON "Emergency_Alerts" ("RequestID", "ContactID")
    WHERE "DeletedAt" IS NULL AND "ContactID" IS NOT NULL;

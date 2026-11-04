-- Lưu chi tiết thao tác quản trị (lý do khóa / xóa tài khoản...) vào nhật ký hệ thống.
-- Chạy thủ công vì ddl-auto = none. CẦN chạy trước khi deploy: nếu thiếu cột này,
-- mọi lượt ghi System_Logs sẽ lỗi (SystemLogService chỉ log.warn nên nghiệp vụ không hỏng, nhưng mất nhật ký).
ALTER TABLE "System_Logs" ADD COLUMN IF NOT EXISTS "Note" TEXT;

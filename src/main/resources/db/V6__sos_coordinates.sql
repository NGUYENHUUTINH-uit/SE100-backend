-- Thêm cột tọa độ GPS và thời điểm kích hoạt từ phía client cho sự kiện SOS trong bảng "Support_Requests".
-- Chạy thủ công trên DB Neon vì ddl-auto = none.
-- CẦN chạy trước khi khởi chạy backend nhánh SE1-69.
ALTER TABLE "Support_Requests" ADD COLUMN IF NOT EXISTS "Latitude" DOUBLE PRECISION;
ALTER TABLE "Support_Requests" ADD COLUMN IF NOT EXISTS "Longitude" DOUBLE PRECISION;
ALTER TABLE "Support_Requests" ADD COLUMN IF NOT EXISTS "TriggeredAt" TIMESTAMP;

-- Lý do đặt lịch và địa điểm tham vấn (glossary GL-22).
-- Location ghi trên suất trống khi chuyên viên tạo lịch, được chép sang lịch hẹn lúc đặt
-- để đổi địa điểm của suất sau này không làm sai lịch đã đặt.
-- Chạy được nhiều lần (DatabaseMigrationInitializer tự chạy khi khởi động).
ALTER TABLE "Counselor_Availability" ADD COLUMN IF NOT EXISTS "Location" VARCHAR(255);
ALTER TABLE "Appointments" ADD COLUMN IF NOT EXISTS "Reason" TEXT;
ALTER TABLE "Appointments" ADD COLUMN IF NOT EXISTS "Location" VARCHAR(255);

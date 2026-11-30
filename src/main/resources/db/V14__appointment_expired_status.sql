-- Bổ sung trạng thái EXPIRED cho appointment_status và siết chặt luật chuyển trạng thái lịch hẹn.
-- LƯU Ý KHI CHẠY THỦ CÔNG TRÊN POSTGRESQL / NEON:
--   1. ALTER TYPE ... ADD VALUE phải được commit ở transaction riêng TRƯỚC khi chạy hàm/trigger hoặc UPDATE dùng 'EXPIRED'.
--   2. Luôn chạy SET TIME ZONE 'Asia/Ho_Chi_Minh' trước câu lệnh UPDATE dùng LOCALTIMESTAMP (mặc định Neon là GMT).

-- Bước 1 (chạy và commit trước tiên):
ALTER TYPE appointment_status ADD VALUE IF NOT EXISTS 'EXPIRED';

-- Bước 2: Cập nhật trigger fn_appointment_rules để nhận EXPIRED là trạng thái kết thúc và chặn xác nhận lịch quá giờ.
CREATE OR REPLACE FUNCTION public.fn_appointment_rules()
 RETURNS trigger
 LANGUAGE plpgsql
AS $function$
DECLARE a "Counselor_Availability"%ROWTYPE;
BEGIN
  IF TG_OP = 'INSERT' OR NEW."AvailabilityID" <> OLD."AvailabilityID" THEN
    SELECT * INTO a FROM "Counselor_Availability" WHERE "AvailabilityID" = NEW."AvailabilityID";
    IF a."DeletedAt" IS NOT NULL THEN
      RAISE EXCEPTION 'Suất % đã bị xóa', NEW."AvailabilityID" USING ERRCODE = 'check_violation';
    END IF;
    IF a."CounselorID" <> NEW."CounselorID" THEN
      RAISE EXCEPTION 'Suất % không thuộc chuyên viên %', NEW."AvailabilityID", NEW."CounselorID"
        USING ERRCODE = 'check_violation';
    END IF;
    -- chép giờ từ suất trống để ràng buộc EXCLUDE chống trùng lịch hoạt động
    NEW."StartTime" := a."StartTime";
    NEW."EndTime"   := a."EndTime";
    IF TG_OP = 'INSERT' AND NEW."StartTime" <= LOCALTIMESTAMP THEN
      RAISE EXCEPTION 'Không đặt được suất đã qua giờ' USING ERRCODE = 'check_violation';
    END IF;
  END IF;

  IF TG_OP = 'INSERT' AND NEW."Status" <> 'PENDING' THEN               -- FR-18
    RAISE EXCEPTION 'Lịch hẹn mới phải ở trạng thái PENDING' USING ERRCODE = 'check_violation';
  END IF;

  IF TG_OP = 'UPDATE' AND NEW."Status" <> OLD."Status" THEN
    -- Không quay lại từ trạng thái kết thúc
    IF OLD."Status" IN ('CANCELLED','COMPLETED','NO_SHOW','EXPIRED') THEN
      RAISE EXCEPTION 'Lịch hẹn đã ở trạng thái kết thúc %', OLD."Status" USING ERRCODE = 'check_violation';
    END IF;
    -- Không xác nhận hoặc giữ lại lịch hẹn đã qua giờ
    IF NEW."Status" = 'CONFIRMED' AND LOCALTIMESTAMP >= NEW."StartTime" THEN
      RAISE EXCEPTION 'Lịch hẹn đã qua giờ, không thể xác nhận' USING ERRCODE = 'check_violation';
    END IF;
    -- Chuyển sang EXPIRED chỉ áp dụng cho lịch chưa xác nhận và đã quá giờ hẹn
    IF NEW."Status" = 'EXPIRED' THEN
      IF OLD."Status" NOT IN ('PENDING','RESCHEDULE_REQUESTED') THEN
        RAISE EXCEPTION 'Chỉ lịch chờ xác nhận hoặc đề nghị đổi lịch mới chuyển sang EXPIRED' USING ERRCODE = 'check_violation';
      END IF;
      IF LOCALTIMESTAMP < NEW."StartTime" THEN
        RAISE EXCEPTION 'Chưa đến giờ hẹn, không thể đánh dấu EXPIRED' USING ERRCODE = 'check_violation';
      END IF;
    END IF;
    -- FR-21: hủy / đề nghị đổi lịch chỉ trước giờ hẹn
    IF NEW."Status" IN ('CANCELLED','RESCHEDULE_REQUESTED') AND LOCALTIMESTAMP >= NEW."StartTime" THEN
      RAISE EXCEPTION 'Chỉ hủy hoặc đổi lịch trước giờ hẹn (FR-21)' USING ERRCODE = 'check_violation';
    END IF;
    -- FR-22, US19: hoàn thành / vắng mặt chỉ sau khi buổi hẹn đã bắt đầu và đã xác nhận
    IF NEW."Status" IN ('COMPLETED','NO_SHOW') THEN
      IF OLD."Status" <> 'CONFIRMED' THEN
        RAISE EXCEPTION 'Chỉ lịch đã xác nhận mới chuyển sang %', NEW."Status" USING ERRCODE = 'check_violation';
      END IF;
      IF LOCALTIMESTAMP < NEW."StartTime" THEN
        RAISE EXCEPTION 'Chưa đến giờ hẹn, không thể ghi %', NEW."Status" USING ERRCODE = 'check_violation';
      END IF;
    END IF;
  END IF;
  RETURN NEW;
END $function$;

-- Bước 3: Chuyển các lịch PENDING / RESCHEDULE_REQUESTED đã quá giờ hiện tại (giờ VN) sang EXPIRED.
SET TIME ZONE 'Asia/Ho_Chi_Minh';
UPDATE "Appointments"
SET "Status" = 'EXPIRED', "UpdatedAt" = LOCALTIMESTAMP
WHERE "DeletedAt" IS NULL
  AND "Status" IN ('PENDING', 'RESCHEDULE_REQUESTED')
  AND "StartTime" <= LOCALTIMESTAMP;

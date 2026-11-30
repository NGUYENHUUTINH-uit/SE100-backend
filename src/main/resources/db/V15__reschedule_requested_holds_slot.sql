-- Giữ khóa suất trống và chống trùng giờ cho trạng thái RESCHEDULE_REQUESTED (SE1-31, SE1-32).
-- Tránh việc sinh viên khác đặt đè hoặc chuyên viên xóa suất trong lúc chờ xử lý đề nghị đổi lịch.

DROP INDEX IF EXISTS uq_appt_active_slot;
CREATE UNIQUE INDEX uq_appt_active_slot
    ON public."Appointments" USING btree ("AvailabilityID")
    WHERE (("Status" = ANY (ARRAY['PENDING'::appointment_status, 'CONFIRMED'::appointment_status, 'RESCHEDULE_REQUESTED'::appointment_status]))
           AND ("DeletedAt" IS NULL));

ALTER TABLE public."Appointments" DROP CONSTRAINT IF EXISTS ex_appt_student_overlap;
ALTER TABLE public."Appointments"
    ADD CONSTRAINT ex_appt_student_overlap
    EXCLUDE USING gist ("StudentID" WITH =, tsrange("StartTime", "EndTime") WITH &&)
    WHERE (("Status" = ANY (ARRAY['PENDING'::appointment_status, 'CONFIRMED'::appointment_status, 'RESCHEDULE_REQUESTED'::appointment_status]))
           AND ("DeletedAt" IS NULL));

ALTER TABLE public."Appointments" DROP CONSTRAINT IF EXISTS ex_appt_counselor_overlap;
ALTER TABLE public."Appointments"
    ADD CONSTRAINT ex_appt_counselor_overlap
    EXCLUDE USING gist ("CounselorID" WITH =, tsrange("StartTime", "EndTime") WITH &&)
    WHERE (("Status" = ANY (ARRAY['PENDING'::appointment_status, 'CONFIRMED'::appointment_status, 'RESCHEDULE_REQUESTED'::appointment_status]))
           AND ("DeletedAt" IS NULL));

CREATE OR REPLACE FUNCTION public.fn_availability_locked()
 RETURNS trigger
 LANGUAGE plpgsql
AS $function$
BEGIN
  IF (NEW."StartTime" <> OLD."StartTime" OR NEW."EndTime" <> OLD."EndTime"
      OR (OLD."DeletedAt" IS NULL AND NEW."DeletedAt" IS NOT NULL))
     AND EXISTS (SELECT 1 FROM "Appointments" ap
                 WHERE ap."AvailabilityID" = OLD."AvailabilityID"
                   AND ap."Status" IN ('PENDING','CONFIRMED','RESCHEDULE_REQUESTED')
                   AND ap."DeletedAt" IS NULL) THEN
    RAISE EXCEPTION 'Suất % đang có lịch hẹn hiệu lực, không sửa/xóa được', OLD."AvailabilityID"
      USING ERRCODE = 'check_violation';
  END IF;
  RETURN NEW;
END $function$;

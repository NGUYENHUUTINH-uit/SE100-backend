-- Bổ sung liên kết lịch hẹn và nội dung hiển thị in-app cho bảng Notifications (FR-20, SE1-32).
ALTER TABLE public."Notifications"
    ADD COLUMN IF NOT EXISTS "AppointmentID" INTEGER REFERENCES public."Appointments"("AppointmentID"),
    ADD COLUMN IF NOT EXISTS "Title" VARCHAR(200),
    ADD COLUMN IF NOT EXISTS "Body" TEXT,
    ADD COLUMN IF NOT EXISTS "ReadAt" TIMESTAMP WITHOUT TIME ZONE;

CREATE INDEX IF NOT EXISTS idx_notifications_appointment
    ON public."Notifications" ("AppointmentID")
    WHERE "AppointmentID" IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_notifications_recipient_created
    ON public."Notifications" ("RecipientUserID", "CreatedAt" DESC);

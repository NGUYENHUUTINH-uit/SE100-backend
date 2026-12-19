-- V23: Link Counseling_Sessions to auto-created follow-up Appointment and add SUPPORT_REQUEST notification type.
-- NOTE: ALTER TYPE ... ADD VALUE must execute outside an explicit transaction block in PostgreSQL.

ALTER TABLE "Counseling_Sessions"
    ADD COLUMN IF NOT EXISTS "FollowUpAppointmentID" INT REFERENCES "Appointments"("AppointmentID");

ALTER TYPE notification_type ADD VALUE IF NOT EXISTS 'SUPPORT_REQUEST';

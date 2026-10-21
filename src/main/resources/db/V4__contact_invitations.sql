-- Người liên hệ chỉ đăng ký được khi có lời mời của sinh viên.
-- Dòng Emergency_Contacts được tạo lúc mời (UserID = NULL), gán UserID khi người liên hệ chấp nhận.
-- Chạy thủ công vì ddl-auto = none.
ALTER TABLE "Emergency_Contacts" ALTER COLUMN "UserID" DROP NOT NULL;

-- BR-01/FR-05: mỗi thứ tự ưu tiên chỉ một người liên hệ / lời mời còn hiệu lực
CREATE UNIQUE INDEX IF NOT EXISTS uq_emergency_contacts_student_priority
    ON "Emergency_Contacts" ("StudentID", "Priority") WHERE "DeletedAt" IS NULL;

-- Không mời trùng một số điện thoại cho cùng sinh viên
CREATE UNIQUE INDEX IF NOT EXISTS uq_emergency_contacts_student_phone
    ON "Emergency_Contacts" ("StudentID", "PhoneNumber") WHERE "DeletedAt" IS NULL;

-- Tra mã OTP theo số điện thoại khi người liên hệ đăng ký / chấp nhận lời mời
CREATE INDEX IF NOT EXISTS idx_contact_verifications_phone
    ON "Contact_Verifications" ("PhoneNumber");

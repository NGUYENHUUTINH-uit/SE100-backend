-- =========================================================================
-- V9: Mở rộng Student_Roster với đầy đủ thông tin học vụ và tự động đồng bộ (SSO Auto-Sync)
-- Đáp ứng yêu cầu: Sinh viên khi đăng ký/đăng nhập tự động có đầy đủ thông tin từ trường.
-- =========================================================================

-- 1. Thêm các cột học vụ vào bảng "Student_Roster" nếu chưa tồn tại
ALTER TABLE "Student_Roster"
    ADD COLUMN IF NOT EXISTS "DateOfBirth"   DATE,
    ADD COLUMN IF NOT EXISTS "Gender"        VARCHAR(20),
    ADD COLUMN IF NOT EXISTS "PhoneNumber"   VARCHAR(20),
    ADD COLUMN IF NOT EXISTS "Faculty"       VARCHAR(255),
    ADD COLUMN IF NOT EXISTS "Major"         VARCHAR(255),
    ADD COLUMN IF NOT EXISTS "AdmissionYear" INT,
    ADD COLUMN IF NOT EXISTS "University"    VARCHAR(255) DEFAULT 'Trường ĐH Công nghệ Thông tin',
    ADD COLUMN IF NOT EXISTS "HomeAddress"   VARCHAR(500);

-- Bổ sung cột PersonalEmail vào bảng "Students" nếu chưa tồn tại
ALTER TABLE "Students"
    ADD COLUMN IF NOT EXISTS "PersonalEmail" VARCHAR(255);

-- 2. Cập nhật dữ liệu danh sách sinh viên trường cấp đầy đủ
INSERT INTO "Student_Roster" (
    "StudentCode", "SchoolEmail", "FullName", "DateOfBirth", "Gender",
    "PhoneNumber", "Faculty", "Major", "AdmissionYear", "University", "HomeAddress"
) VALUES
    ('21522648', '21522648@gm.uit.edu.vn', 'Nguyen Huu Tinh', '2003-05-15', 'Nam',
     '0912345678', 'Khoa Kỹ thuật Phần mềm', 'Kỹ thuật Phần mềm', 2021,
     'Trường ĐH Công nghệ Thông tin', 'Ký túc xá Khu B ĐHQG-HCM, Dĩ An, Bình Dương'),
    ('23520101', '23520101@gm.uit.edu.vn', 'Nguyễn Văn An', '2005-02-10', 'Nam',
     '0981112233', 'Khoa Khoa học Máy tính', 'Khoa học Máy tính', 2023,
     'Trường ĐH Công nghệ Thông tin', 'Ký túc xá Khu A ĐHQG-HCM, TP. Thủ Đức, TP.HCM'),
    ('23520102', '23520102@gm.uit.edu.vn', 'Trần Thị Bình', '2005-08-20', 'Nữ',
     '0982223344', 'Khoa Hệ thống Thông tin', 'Hệ thống Thông tin', 2023,
     'Trường ĐH Công nghệ Thông tin', 'Phường Linh Trung, TP. Thủ Đức, TP.HCM'),
    ('23520103', '23520103@gm.uit.edu.vn', 'Lê Hoàng Cường', '2005-11-03', 'Nam',
     '0983334455', 'Khoa Mạng máy tính & Truyền thông', 'An toàn thông tin', 2023,
     'Trường ĐH Công nghệ Thông tin', 'Ký túc xá Khu B ĐHQG-HCM, Dĩ An, Bình Dương'),
    ('23520104', '23520104@gm.uit.edu.vn', 'Phạm Minh Dung', '2005-04-12', 'Nữ',
     '0984445566', 'Khoa Kỹ thuật Phần mềm', 'Kỹ thuật Phần mềm', 2023,
     'Trường ĐH Công nghệ Thông tin', 'Phường Đông Hòa, Dĩ An, Bình Dương'),
    ('23520105', '23520105@gm.uit.edu.vn', 'Hoàng Gia Hân', '2005-09-25', 'Nữ',
     '0985556677', 'Khoa Khoa học và Kỹ thuật Thông tin', 'Khoa học Dữ liệu', 2023,
     'Trường ĐH Công nghệ Thông tin', 'Ký túc xá Khu B ĐHQG-HCM, Dĩ An, Bình Dương'),
    ('24520106', '24520106@gm.uit.edu.vn', 'Võ Quốc Khánh', '2006-01-18', 'Nam',
     '0986667788', 'Khoa Khoa học Máy tính', 'Trí tuệ Nhân tạo', 2024,
     'Trường ĐH Công nghệ Thông tin', 'Ký túc xá Khu A ĐHQG-HCM, TP. Thủ Đức, TP.HCM'),
    ('24520107', '24520107@gm.uit.edu.vn', 'Đặng Thu Lan', '2006-06-30', 'Nữ',
     '0987778899', 'Khoa Kỹ thuật Máy tính', 'Thiết kế Vi mạch', 2024,
     'Trường ĐH Công nghệ Thông tin', 'Phường Linh Tây, TP. Thủ Đức, TP.HCM'),
    ('24520108', '24520108@gm.uit.edu.vn', 'Bùi Đức Minh', '2006-12-05', 'Nam',
     '0988889900', 'Khoa Kỹ thuật Phần mềm', 'Kỹ thuật Phần mềm', 2024,
     'Trường ĐH Công nghệ Thông tin', 'Ký túc xá Khu B ĐHQG-HCM, Dĩ An, Bình Dương'),
    ('24520109', '24520109@gm.uit.edu.vn', 'Ngô Bảo Ngọc', '2006-03-22', 'Nữ',
     '0989990011', 'Khoa Hệ thống Thông tin', 'Thương mại Điện tử', 2024,
     'Trường ĐH Công nghệ Thông tin', 'Ký túc xá Khu B ĐHQG-HCM, Dĩ An, Bình Dương'),
    ('24520110', '24520110@gm.uit.edu.vn', 'Huỳnh Tấn Phát', '2006-07-14', 'Nam',
     '0980001122', 'Khoa Mạng máy tính & Truyền thông', 'Mạng máy tính', 2024,
     'Trường ĐH Công nghệ Thông tin', 'Phường Tăng Nhơn Phú B, TP. Thủ Đức, TP.HCM')
ON CONFLICT ("StudentCode") DO UPDATE SET
    "DateOfBirth"   = EXCLUDED."DateOfBirth",
    "Gender"        = EXCLUDED."Gender",
    "PhoneNumber"   = EXCLUDED."PhoneNumber",
    "Faculty"       = EXCLUDED."Faculty",
    "Major"         = EXCLUDED."Major",
    "AdmissionYear" = EXCLUDED."AdmissionYear",
    "University"    = EXCLUDED."University",
    "HomeAddress"   = EXCLUDED."HomeAddress";

-- 3. Tự động đồng bộ ngược lại cho các sinh viên đã đăng ký trước đây nếu đang thiếu thông tin
UPDATE "Students" s
SET "DateOfBirth"   = COALESCE(s."DateOfBirth", r."DateOfBirth"),
    "Gender"        = COALESCE(s."Gender", r."Gender"),
    "PhoneNumber"   = COALESCE(s."PhoneNumber", r."PhoneNumber"),
    "Faculty"       = COALESCE(s."Faculty", r."Faculty"),
    "Major"         = COALESCE(s."Major", r."Major"),
    "AdmissionYear" = COALESCE(s."AdmissionYear", r."AdmissionYear"),
    "University"    = COALESCE(s."University", r."University", 'Trường ĐH Công nghệ Thông tin'),
    "CurrentAddress"= COALESCE(s."CurrentAddress", r."HomeAddress")
FROM "Student_Roster" r
WHERE s."StudentCode" = r."StudentCode";

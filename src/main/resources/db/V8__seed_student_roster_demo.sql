-- Danh sách sinh viên GIẢ LẬP để thử đăng ký (NFR-14: không dùng dữ liệu cá nhân thật).
-- Chạy được nhiều lần: dòng đã có (trùng MSSV/email) được bỏ qua.
INSERT INTO "Student_Roster" ("StudentCode", "SchoolEmail", "FullName") VALUES
    ('23520101', '23520101@gm.uit.edu.vn', 'Nguyễn Văn An'),
    ('23520102', '23520102@gm.uit.edu.vn', 'Trần Thị Bình'),
    ('23520103', '23520103@gm.uit.edu.vn', 'Lê Hoàng Cường'),
    ('23520104', '23520104@gm.uit.edu.vn', 'Phạm Minh Dung'),
    ('23520105', '23520105@gm.uit.edu.vn', 'Hoàng Gia Hân'),
    ('24520106', '24520106@gm.uit.edu.vn', 'Võ Quốc Khánh'),
    ('24520107', '24520107@gm.uit.edu.vn', 'Đặng Thu Lan'),
    ('24520108', '24520108@gm.uit.edu.vn', 'Bùi Đức Minh'),
    ('24520109', '24520109@gm.uit.edu.vn', 'Ngô Bảo Ngọc'),
    ('24520110', '24520110@gm.uit.edu.vn', 'Huỳnh Tấn Phát')
ON CONFLICT DO NOTHING;

-- Lỗi #1 (06/12): sinh viên chọn bật SOS lúc mời nhưng sau khi người liên hệ xác minh SOS vẫn tắt.
-- Lưu lựa chọn lúc mời; quyền nhận cảnh báo chỉ được bật khi người liên hệ nhập đúng mã mời (FR-06/FR-08).
-- Lưu ý: KHÔNG tự động chạy bởi app; chạy thủ công trên Neon DB (giống các V*.sql khác).

ALTER TABLE "Emergency_Contacts"
    ADD COLUMN IF NOT EXISTS "GrantAlertOnAccept" BOOLEAN NOT NULL DEFAULT FALSE;

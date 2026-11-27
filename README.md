### Cấu hình FCM (tùy chọn khi chạy backend local)
- Không đặt gì cả: backend vẫn chạy, FCM bị tắt (cảnh báo ghi FAILED / FIREBASE_NOT_CONFIGURED).
- Muốn test gửi thông báo: xin được thêm vào Firebase project (Users and permissions),
  tải key tại Project settings > Service accounts > Generate new private key.
- Lưu file NGOÀI repo, đặt biến môi trường FIREBASE_CREDENTIALS_PATH trỏ tới file.
- Tuyệt đối không commit file này. Nếu lỡ lộ, xóa key trong console và tạo key mới.

### Gửi thông báo FCM từ module khác
- Gửi tin: gọi FcmPushService (nhận token và nội dung tối giản, tự xử lý token chết).
- Token người nhận lấy từ DeviceTokenRepository theo userId.
- Quy tắc: nội dung màn hình khóa phải chung chung, không có tên, lý do khám, hay nhóm vấn đề.
- Nếu cần thêm loại thông báo mới, nhắn Tiến để cùng tách channel và deep-link.
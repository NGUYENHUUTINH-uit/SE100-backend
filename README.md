### Cấu hình FCM (tùy chọn khi chạy backend local)
- Không đặt gì cả: backend vẫn chạy, FCM bị tắt (cảnh báo ghi FAILED / FIREBASE_NOT_CONFIGURED).
- Muốn test gửi thông báo: xin được thêm vào Firebase project (Users and permissions),
  tải key tại Project settings > Service accounts > Generate new private key.
- Lưu file NGOÀI repo, đặt biến môi trường FIREBASE_CREDENTIALS_PATH trỏ tới file, ví dụ trong `.env`:
  `FIREBASE_CREDENTIALS_PATH=/Users/<ten-may>/secrets/firebase-service-account.json` (dùng đường dẫn tuyệt đối).
- Kiểm tra: chạy lại backend, log không còn dòng "Chưa cấu hình FIREBASE_CREDENTIALS_PATH" là đã nối được.
- Tuyệt đối không commit file này. Nếu lỡ lộ, xóa key trong console và tạo key mới.

### Gửi thông báo FCM từ module khác
- Gửi tin: gọi FcmPushService (nhận token và nội dung tối giản, tự xử lý token chết).
- Token người nhận lấy từ DeviceTokenRepository theo userId.
- Quy tắc: nội dung màn hình khóa phải chung chung, không có tên, lý do khám, hay nhóm vấn đề.
- Nếu cần thêm loại thông báo mới, nhắn Tiến để cùng tách channel và deep-link.
- Gửi cho nhân sự (chuyên viên, quản trị viên): gọi StaffPushService, chạy nền, tự xóa token chết.

### SOS trên web chuyên viên: leo thang và thao tác (FR-28, FR-29, FR-38, FR-39, FR-54)
Job `SosEscalationServiceImpl` quét mỗi 20 giây (`app.sos.escalation-check-interval-ms`), mốc thời gian lấy từ System_Config:
- Quá `BackupEscalationMinutes` (mặc định 3 phút) chưa ai tiếp nhận: ghi `BackupNotifiedAt`, tạo Notifications
  `BACKUP_ESCALATION` cho chuyên viên dự phòng của ca trực (chưa xếp ca thì mọi chuyên viên đang hoạt động), gửi push.
- Quá `OverdueMinutes` (mặc định 8 phút) vẫn chưa ai nhận: trạng thái `OVERDUE`, ghi `EscalatedToSupervisorAt`,
  tạo Notifications `OVERDUE_ESCALATION` cho đầu mối giám sát của ca (`EscalationContactID`;
  chưa có thì mọi quản trị viên đang hoạt động), gửi push.
- Tắt job (ví dụ khi test nối DB dùng chung): `app.sos.escalation.enabled=false`.

API `/api/v1/counselor/sos` (chỉ COUNSELOR):

| Method | Đường dẫn | Ghi chú |
| --- | --- | --- |
| GET | `/` | SOS chưa đóng (kể cả bấm nhầm chưa đóng) |
| GET | `/{id}` | Chi tiết, kèm nhật ký gọi và nhật ký hành động |
| POST | `/{id}/acknowledge` | Đã tiếp nhận, khóa sự kiện; người bấm sau nhận 409 (5005) |
| POST | `/{id}/calls` | `{result, note}` ghi cuộc gọi sinh viên; ACKNOWLEDGED chuyển IN_PROGRESS |
| GET | `/handover-candidates` | Chuyên viên khác đang hoạt động |
| POST | `/{id}/handover` | `{toCounselorId, note}`; trigger DB tự đổi người phụ trách |
| POST | `/{id}/false-sos` | `{reason}`; không gỡ được |
| POST | `/{id}/close` | `{resolutionNote}`; cần ít nhất một cuộc gọi tới sinh viên (5004) |

Các thao tác sau khi tiếp nhận chỉ người đang phụ trách làm được (403, mã 5010), sự kiện đã đóng trả 5003.

### Push thông báo ra trình duyệt (web chuyên viên)
1. Backend: cấu hình FIREBASE_CREDENTIALS_PATH như trên (cùng Firebase project với app Android).
2. Web (SE100-FE): điền các biến `NEXT_PUBLIC_FIREBASE_*` vào `.env.local`, xem README của SE100-FE.
3. Chuyên viên/quản trị viên đăng nhập web và bấm "Cho phép" thông báo; web tự gửi token lên
   `PUT /api/v1/devices/token` với `platform=WEB`, đăng xuất thì gỡ qua `POST /api/v1/devices/token/unregister`.
4. Thử: tạo một SOS từ app sinh viên, không tiếp nhận; sau 3 phút chuyên viên nhận push "SOS cần chuyên viên dự phòng",
   sau 8 phút đầu mối giám sát nhận push "SOS quá hạn tiếp nhận". Bấm vào thông báo mở `/tickets/{id}`.

### Migration CSDL
Backend **không tự chạy** file SQL nào khi khởi động. Các file `src/main/resources/db/V*.sql` được giữ lại làm lịch sử
schema; DB Neon dùng chung đã chạy đủ. Khi có file migration mới, một người chạy tay một lần rồi báo nhóm:
```bash
set -a && . ./.env && set +a; HOSTDB=${DB_URL#jdbc:postgresql://}
PGPASSWORD="$DB_PASSWORD" psql "postgresql://$DB_USERNAME@${HOSTDB}" -v ON_ERROR_STOP=1 -f src/main/resources/db/V18__ten_file.sql
```

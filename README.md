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

### Phân quyền theo 4 vai trò (9.1)
Mỗi khu vực bị chặn hai lớp: theo URL trong `SecurityConfig` và `@PreAuthorize` trên controller.
Mỗi request đọc lại vai trò và trạng thái tài khoản từ DB, nên tài khoản bị khóa mất quyền ngay dù token còn hạn.

| Khu vực | STUDENT | CONTACT | COUNSELOR | ADMIN |
| --- | :-: | :-: | :-: | :-: |
| `/api/v1/students/**`, `/api/v1/sos`, `/api/v1/support-requests` | ✅ | | | |
| `/api/v1/contacts/**` | | ✅ | | |
| `/api/v1/counselor/**` | | | ✅ | |
| `/api/v1/admin/**` | | | | ✅ |
| Kết quả khảo sát (`/api/v1/surveys/results/**`) | của mình | | ✅ | ❌ |
| Quản lý bộ khảo sát (tạo, duyệt, danh sách) | | | ✅ | ✅ |
| `/api/v1/devices/token` | ✅ | ✅ | ✅ | ✅ |

- Kết quả khảo sát là dữ liệu tâm lý: quản trị viên không xem được (403), sinh viên chỉ xem phiếu của mình.
- Đăng nhập tách cổng: `/auth/student/login`, `/auth/contact/login`, `/auth/staff/login` (chuyên viên + quản trị viên); sai cổng bị từ chối.

### Bảo mật cơ bản (9.3)
Đã sửa:
1. **Không còn đặt lại mật khẩu admin khi khởi động.** Trước đây `AdminDataInitializer` mỗi lần chạy đều ghi đè mật khẩu
   `admin` bằng `Admin@2026`, mở khóa lại tài khoản và in mật khẩu ra log. Giờ chỉ tạo admin khi DB chưa có, mật khẩu lấy từ
   `ADMIN_INITIAL_PASSWORD`, log không chứa mật khẩu.
2. **Chống dò mật khẩu:** sai 5 lần liên tiếp thì tài khoản bị khóa đăng nhập 15 phút (HTTP 429, mã 1013), áp dụng cho cả 3 cổng
   đăng nhập. Đăng nhập đúng thì bộ đếm về 0. Bộ đếm nằm trong bộ nhớ nên mất khi khởi động lại backend (`LoginAttemptLimiter`).
3. **Không in câu SQL ra log theo mặc định** (`JPA_SHOW_SQL=false`).
4. **Tắt được Swagger khi deploy** (`SWAGGER_ENABLED=false`).

Đã có sẵn từ trước:
- Mật khẩu lưu bằng BCrypt, có chính sách độ mạnh mật khẩu.
- Sai tài khoản hay sai mật khẩu trả cùng một lỗi và cùng thời gian xử lý (không dò được tài khoản tồn tại).
- `JWT_SECRET` tối thiểu 32 byte; refresh token bị dùng lại thì thu hồi toàn bộ phiên.
- OTP đăng ký và mã lời mời chỉ lưu bản băm, sai 5 lần thì hủy mã.
- Lỗi không lường trước chỉ trả thông báo chung, không lộ stack trace; truy vấn dùng JPA có tham số.

Còn lại (chưa làm): rút ngắn access token (đang 24 giờ), HTTPS khi deploy.

#### Biến môi trường liên quan
| Biến | Mặc định | Ý nghĩa |
| --- | --- | --- |
| `ADMIN_INITIAL_PASSWORD` | `Admin@2026` | Chỉ dùng khi DB chưa có tài khoản `admin`. Admin đã có thì không bị đặt lại mật khẩu khi khởi động. |
| `SWAGGER_ENABLED` | `true` | Đặt `false` khi deploy thật để ẩn `/swagger-ui.html` và `/v3/api-docs`. |
| `JPA_SHOW_SQL` | `false` | Bật `true` khi cần xem câu SQL lúc debug. |

- Khi `MAIL_HOST` để trống, mã OTP đăng ký được in ra log. Chỉ dùng khi dev; deploy thật phải cấu hình SMTP.

### Quy chuẩn bộ khảo sát
Tạo trên web (Khảo sát → Tạo bộ khảo sát, có nút điền mẫu chuẩn) hoặc `POST /api/v1/surveys` (quản trị viên / chuyên viên).
Bộ mới chờ duyệt; chỉ chuyên viên duyệt và kích hoạt. Backend từ chối (lỗi 6007/6008) nếu:
- Trùng cặp tên + phiên bản với bộ đã có; thiếu câu hỏi, lựa chọn hoặc ngưỡng.
- Trùng `id` câu hỏi, trùng `id` lựa chọn (trong cả bộ), hoặc điểm lựa chọn âm.
- `maxScore` khác tổng điểm cao nhất của các câu.
- Các ngưỡng không nối tiếp từ 0 tới `maxScore` (bị hở hoặc chồng nhau).

Khi sinh viên nộp phiếu, backend **tự tra điểm theo `optionId`**, bỏ qua `score` app gửi lên; câu hỏi hoặc lựa chọn không thuộc bộ đề, hay trả lời trùng một câu, bị từ chối.
Muốn sửa bộ đang dùng: tạo phiên bản mới cùng tên; kích hoạt bản mới sẽ tự tắt các bản cũ cùng tên.

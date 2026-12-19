package com.se100.se100backend.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum ErrorCode {
    // Lỗi hệ thống chung (10xx)
    UNCATEGORIZED_EXCEPTION(9999, "Lỗi không xác định từ hệ thống", HttpStatus.INTERNAL_SERVER_ERROR),
    INVALID_KEY(1001, "Khóa thông điệp không hợp lệ", HttpStatus.BAD_REQUEST),
    UNAUTHENTICATED(1002, "Chưa xác thực, vui lòng đăng nhập", HttpStatus.UNAUTHORIZED),
    UNAUTHORIZED(1003, "Bạn không có quyền truy cập chức năng này", HttpStatus.FORBIDDEN),
    INVALID_REQUEST(1004, "Dữ liệu yêu cầu không hợp lệ", HttpStatus.BAD_REQUEST),
    INVALID_CREDENTIALS(1005, "Tên đăng nhập hoặc mật khẩu không chính xác", HttpStatus.UNAUTHORIZED),
    STAFF_ONLY(1006, "Cổng này chỉ dành cho Chuyên viên và Quản trị viên", HttpStatus.FORBIDDEN),
    REFRESH_TOKEN_INVALID(1007, "Phiên đăng nhập không hợp lệ hoặc đã hết hạn, vui lòng đăng nhập lại", HttpStatus.UNAUTHORIZED),
    STUDENT_ONLY(1008, "Cổng này chỉ dành cho Sinh viên", HttpStatus.FORBIDDEN),
    CONTACT_ONLY(1009, "Cổng này chỉ dành cho Người liên hệ khẩn cấp", HttpStatus.FORBIDDEN),
    EMAIL_SEND_FAILED(1012, "Không gửi được email xác minh, vui lòng thử lại sau", HttpStatus.SERVICE_UNAVAILABLE),
    TOO_MANY_LOGIN_ATTEMPTS(1013, "Đăng nhập sai quá nhiều lần, vui lòng thử lại sau 15 phút", HttpStatus.TOO_MANY_REQUESTS),
    DATA_CONFLICT(1011, "Dữ liệu vừa bị thay đổi bởi thao tác khác, vui lòng thử lại", HttpStatus.CONFLICT),

    // Lỗi người dùng & sinh viên (20xx)
    USER_NOT_EXISTED(2001, "Người dùng không tồn tại", HttpStatus.NOT_FOUND),
    USER_EXISTED(2002, "Tên đăng nhập đã tồn tại trong hệ thống", HttpStatus.CONFLICT),
    STUDENT_ROSTER_NOT_FOUND(2003, "Mã sinh viên hoặc email trường không nằm trong danh sách trường cung cấp", HttpStatus.BAD_REQUEST),
    STUDENT_NOT_VERIFIED(2004, "Sinh viên chưa xác minh email hoặc chưa đồng ý đủ 4 phạm vi thu thập dữ liệu", HttpStatus.BAD_REQUEST),
    ROLE_IMMUTABLE(2005, "Không được phép thay đổi vai trò tài khoản", HttpStatus.BAD_REQUEST),
    ACCOUNT_NOT_ACTIVATED(2006, "Tài khoản chưa được kích hoạt", HttpStatus.FORBIDDEN),
    ACCOUNT_LOCKED(2007, "Tài khoản đã bị khóa hoặc tạm ngưng, vui lòng liên hệ quản trị viên", HttpStatus.FORBIDDEN),
    CURRENT_PASSWORD_INCORRECT(2008, "Mật khẩu hiện tại không chính xác", HttpStatus.BAD_REQUEST),
    PASSWORD_SAME_AS_OLD(2009, "Mật khẩu mới phải khác mật khẩu hiện tại", HttpStatus.BAD_REQUEST),
    PASSWORD_CONFIRM_MISMATCH(2010, "Xác nhận mật khẩu mới không khớp", HttpStatus.BAD_REQUEST),
    SELF_ACTION_FORBIDDEN(2011, "Không thể thực hiện thao tác này trên chính tài khoản của bạn", HttpStatus.BAD_REQUEST),
    LAST_ACTIVE_ADMIN(2012, "Không thể khóa hoặc xóa quản trị viên đang hoạt động cuối cùng", HttpStatus.CONFLICT),
    INVALID_STATUS_TRANSITION(2013, "Không thể chuyển tài khoản sang trạng thái này", HttpStatus.BAD_REQUEST),
    INVALID_STAFF_ROLE(2014, "Chỉ được tạo tài khoản nhân sự với vai trò COUNSELOR hoặc ADMIN", HttpStatus.BAD_REQUEST),
    STUDENT_ALREADY_REGISTERED(2015, "Mã sinh viên hoặc email này đã đăng ký tài khoản", HttpStatus.CONFLICT),
    OTP_RESEND_TOO_SOON(2016, "Vui lòng đợi trước khi yêu cầu mã xác minh mới", HttpStatus.TOO_MANY_REQUESTS),
    STUDENT_NOT_FOUND(2017, "Không tìm thấy hồ sơ sinh viên", HttpStatus.NOT_FOUND),
    PASSWORD_RESET_ACCOUNT_NOT_FOUND(2018, "Không tìm thấy tài khoản sinh viên khớp với mã sinh viên và email trường", HttpStatus.BAD_REQUEST),

    // Lỗi người liên hệ khẩn cấp (30xx)
    CONTACT_MAX_LIMIT(3001, "Mỗi sinh viên chỉ được đăng ký tối đa 2 người liên hệ khẩn cấp", HttpStatus.BAD_REQUEST),
    CONTACT_NOT_FOUND(3002, "Không tìm thấy người liên hệ khẩn cấp", HttpStatus.NOT_FOUND),
    CONTACT_NOT_VERIFIED(3003, "Người liên hệ chưa được xác minh số điện thoại hoặc chưa cấp quyền nhận cảnh báo", HttpStatus.BAD_REQUEST),
    OTP_INVALID_OR_EXPIRED(3004, "Mã OTP không chính xác hoặc đã hết hạn", HttpStatus.BAD_REQUEST),
    PHONE_ALREADY_REGISTERED(3006, "Số điện thoại này đã có tài khoản, vui lòng đăng nhập rồi chấp nhận lời mời", HttpStatus.CONFLICT),
    CONTACT_PRIORITY_TAKEN(3007, "Thứ tự ưu tiên này đã có người liên hệ hoặc lời mời đang chờ", HttpStatus.CONFLICT),
    CONTACT_ALREADY_INVITED(3008, "Số điện thoại này đã là người liên hệ hoặc đang có lời mời chờ chấp nhận", HttpStatus.CONFLICT),
    INVITATION_NOT_PENDING(3009, "Lời mời đã được chấp nhận, đã hết hạn hoặc đã bị thu hồi", HttpStatus.BAD_REQUEST),
    CONTACT_SELF_INVITE(3010, "Không thể mời chính số điện thoại của bạn làm người liên hệ", HttpStatus.BAD_REQUEST),
    PHONE_INVALID(3011, "Số điện thoại không hợp lệ", HttpStatus.BAD_REQUEST),
    RESET_TOKEN_INVALID_OR_EXPIRED(3012, "Phiên đặt lại mật khẩu không hợp lệ hoặc đã hết hạn, vui lòng xác thực lại mã OTP", HttpStatus.BAD_REQUEST),

    // Lỗi Lịch hẹn & Tham vấn (40xx)
    SLOT_ALREADY_BOOKED(4001, "Suất trống này đã có lịch hẹn được đặt", HttpStatus.CONFLICT),
    APPOINTMENT_NOT_FOUND(4002, "Không tìm thấy lịch hẹn", HttpStatus.NOT_FOUND),
    APPOINTMENT_TIME_INVALID(4003, "Thời gian đặt lịch không hợp lệ hoặc đã qua", HttpStatus.BAD_REQUEST),
    CANNOT_CANCEL_PAST_APPOINTMENT(4004, "Chỉ được hủy hoặc đổi lịch trước giờ hẹn", HttpStatus.BAD_REQUEST),
    AVAILABILITY_OVERLAP(4005, "Khung giờ này trùng với lịch làm việc đã có", HttpStatus.CONFLICT),
    AVAILABILITY_NOT_FOUND(4006, "Không tìm thấy suất trống", HttpStatus.NOT_FOUND),
    STUDENT_APPOINTMENT_OVERLAP(4007, "Bạn đã có lịch hẹn khác trùng giờ này", HttpStatus.CONFLICT),
    APPOINTMENT_STATUS_INVALID(4008, "Trạng thái lịch hẹn không hợp lệ cho thao tác này", HttpStatus.BAD_REQUEST),
    APPOINTMENT_ACCESS_DENIED(4009, "Bạn không có quyền thao tác trên lịch hẹn này", HttpStatus.FORBIDDEN),
    APPOINTMENT_NOT_STARTED_YET(4010, "Chưa đến giờ hẹn, chưa thể ghi nhận hoàn thành hoặc vắng mặt", HttpStatus.BAD_REQUEST),
    SESSION_EDIT_FORBIDDEN(4011, "Chỉ chuyên viên thực hiện buổi tham vấn mới có quyền sửa ghi chú", HttpStatus.FORBIDDEN),
    SESSION_TIME_INVALID(4012, "Giờ kết thúc phiên tham vấn phải sau giờ bắt đầu", HttpStatus.BAD_REQUEST),
    NOTIFICATION_NOT_FOUND(4013, "Không tìm thấy thông báo", HttpStatus.NOT_FOUND),

    // Lỗi Yêu cầu hỗ trợ & SOS (50xx)
    REQUEST_NOT_FOUND(5001, "Không tìm thấy yêu cầu hỗ trợ hoặc sự kiện SOS", HttpStatus.NOT_FOUND),
    DUPLICATE_SOS_REQUEST(5002, "Yêu cầu SOS gửi lặp đã được tiếp nhận xử lý", HttpStatus.CONFLICT),
    EVENT_ALREADY_CLOSED(5003, "Sự kiện hỗ trợ đã đóng, không thể thao tác thêm", HttpStatus.BAD_REQUEST),
    CANNOT_CLOSE_WITHOUT_CALL_LOG(5004, "Sự kiện SOS chưa có nhật ký gọi điện thoại cho sinh viên, không thể đóng", HttpStatus.BAD_REQUEST),
    REQUEST_ALREADY_ACKNOWLEDGED(5005, "Yêu cầu hỗ trợ này đã được chuyên viên khác tiếp nhận", HttpStatus.CONFLICT),
    REQUEST_STATUS_INVALID_FOR_ACKNOWLEDGE(5006, "Yêu cầu hỗ trợ không ở trạng thái chờ tiếp nhận", HttpStatus.BAD_REQUEST),
    PROFILE_NOT_FOUND(5007, "Không tìm thấy hồ sơ hỗ trợ", HttpStatus.NOT_FOUND),
    PROFILE_ACCESS_DENIED(5008, "Bạn không có quyền truy cập hồ sơ hỗ trợ này", HttpStatus.FORBIDDEN),
    STUDENT_PROFILE_ALREADY_EXISTS(5009, "Sinh viên đã có hồ sơ hỗ trợ đang hoạt động", HttpStatus.CONFLICT),
    SOS_NOT_ASSIGNEE(5010, "Chỉ chuyên viên đang phụ trách mới được thao tác trên sự kiện này", HttpStatus.FORBIDDEN),
    SOS_ALREADY_MARKED_FALSE(5011, "Sự kiện đã được đánh dấu bấm nhầm", HttpStatus.BAD_REQUEST),
    HANDOVER_TARGET_INVALID(5012, "Người nhận bàn giao phải là một chuyên viên khác đang hoạt động", HttpStatus.BAD_REQUEST),
    SHIFT_NOT_FOUND(5013, "Không tìm thấy ca trực", HttpStatus.NOT_FOUND),
    SHIFT_INVALID(5014, "Thông tin ca trực không hợp lệ", HttpStatus.BAD_REQUEST),
    SHIFT_OVERLAP(5015, "Ca này trùng giờ với một ca đã có, vui lòng sửa ca cũ hoặc chọn giờ khác", HttpStatus.CONFLICT),
    CONFIG_INVALID(5016, "Giá trị cấu hình vận hành không hợp lệ", HttpStatus.BAD_REQUEST),

    // Lỗi Khảo sát tâm lý (60xx) - SE1-24, SE1-25, SE1-26
    SURVEY_NOT_FOUND(6001, "Không tìm thấy bộ khảo sát", HttpStatus.NOT_FOUND),
    SURVEY_ALREADY_EXISTS(6002, "Bộ khảo sát với tên và phiên bản này đã tồn tại", HttpStatus.CONFLICT),
    SURVEY_NOT_APPROVED(6003, "Bộ khảo sát chưa được phê duyệt, không thể sử dụng", HttpStatus.BAD_REQUEST),
    SURVEY_ALREADY_APPROVED(6004, "Bộ khảo sát đã được phê duyệt trước đó", HttpStatus.BAD_REQUEST),
    COUNSELOR_ONLY_APPROVE(6005, "Chỉ chuyên viên tâm lý mới có thẩm quyền phê duyệt bộ khảo sát", HttpStatus.FORBIDDEN),
    COUNSELOR_NOT_FOUND(6006, "Không tìm thấy thông tin chuyên viên tâm lý", HttpStatus.NOT_FOUND),
    SURVEY_INVALID_QUESTIONS(6007, "Cấu trúc danh sách câu hỏi khảo sát không hợp lệ", HttpStatus.BAD_REQUEST),
    SURVEY_INVALID_SCORING(6008, "Cấu trúc quy tắc tính điểm không hợp lệ", HttpStatus.BAD_REQUEST),
    SURVEY_ACTIVE_VERSION_CONFLICT(6009, "Chỉ có thể kích hoạt bộ khảo sát đã được phê duyệt", HttpStatus.BAD_REQUEST),
    SURVEY_RESULT_NOT_FOUND(6010, "Không tìm thấy kết quả khảo sát", HttpStatus.NOT_FOUND),
    SURVEY_RESULT_ACCESS_DENIED(6011, "Chỉ chuyên viên được phân công hồ sơ của sinh viên mới xem được kết quả khảo sát", HttpStatus.FORBIDDEN),
    ADMIN_ONLY_ACTIVATE(6012, "Chỉ quản trị viên mới có quyền kích hoạt hoặc tắt kích hoạt bộ khảo sát", HttpStatus.FORBIDDEN),
    SURVEY_EDIT_APPROVED_FORBIDDEN(6013, "Không thể chỉnh sửa bộ khảo sát đã được phê duyệt, vui lòng nhân bản sang phiên bản mới", HttpStatus.BAD_REQUEST),
    SURVEY_DELETE_ACTIVE_FORBIDDEN(6014, "Không thể xóa bộ khảo sát đang kích hoạt, vui lòng tắt kích hoạt hoặc chuyển sang bộ khác trước", HttpStatus.BAD_REQUEST),

    // Lỗi Báo cáo & Thống kê (70xx) - SE1-45, SE1-46
    REPORT_PERIOD_INVALID(7001, "Khoảng thời gian báo cáo không hợp lệ: ngày kết thúc phải lớn hơn hoặc bằng ngày bắt đầu", HttpStatus.BAD_REQUEST),
    REPORT_TYPE_UNSUPPORTED(7002, "Loại báo cáo này chưa được hỗ trợ", HttpStatus.BAD_REQUEST),
    REPORT_PERIOD_TOO_LARGE(7003, "Khoảng thời gian báo cáo tối đa là 36 tháng", HttpStatus.BAD_REQUEST),

    // Lỗi Đánh giá chuyên viên & Ảnh đại diện (80xx)
    RATING_NOT_ELIGIBLE(8001, "Mục này chưa đủ điều kiện để đánh giá chuyên viên", HttpStatus.BAD_REQUEST),
    RATING_ALREADY_SUBMITTED(8002, "Bạn đã đánh giá mục này trước đó", HttpStatus.CONFLICT),
    AVATAR_INVALID(8003, "Ảnh đại diện không hợp lệ (chỉ hỗ trợ ảnh JPEG/PNG/WebP tối đa 5MB)", HttpStatus.BAD_REQUEST);

    private final int code;
    private final String message;
    private final HttpStatus httpStatus;

    ErrorCode(int code, String message, HttpStatus httpStatus) {
        this.code = code;
        this.message = message;
        this.httpStatus = httpStatus;
    }
}

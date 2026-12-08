package com.se100.se100backend.service;

import com.se100.se100backend.dto.sos.*;
import com.se100.se100backend.entity.User;

import java.util.List;

public interface CounselorSosService {

    /** SOS chưa đóng, mới nhất trước */
    List<CounselorSosResponse> listActive(User counselor);

    /** Danh sách SOS, có thể kèm các sự kiện đã đóng trong 24 giờ gần nhất */
    default List<CounselorSosResponse> listQueue(User counselor, boolean includeClosed) {
        return listActive(counselor);
    }

    /** Kèm nhật ký gọi và nhật ký hành động */
    CounselorSosResponse getDetail(User counselor, Integer requestId);

    default CounselorSosResponse getDetail(User counselor, Integer requestId, boolean audit) {
        return getDetail(counselor, requestId);
    }

    /** "Đã tiếp nhận": gán cho chuyên viên và khóa sự kiện, người đến sau nhận lỗi xung đột */
    CounselorSosResponse acknowledge(User counselor, Integer requestId);

    // Các thao tác dưới đây chỉ người đang phụ trách được làm, sự kiện chưa đóng

    CounselorSosResponse logStudentCall(User counselor, Integer requestId, SosCallRequest body);

    CounselorSosResponse handover(User counselor, Integer requestId, SosHandoverRequest body);

    CounselorSosResponse markFalseSos(User counselor, Integer requestId, SosFalseRequest body);

    /** FR-39, FR-54: cần kết quả xử lý và ít nhất một cuộc gọi tới sinh viên */
    CounselorSosResponse close(User counselor, Integer requestId, SosCloseRequest body);

    /** Chuyên viên khác đang hoạt động, để chọn người nhận bàn giao */
    List<SosCounselorOption> handoverCandidates(User counselor);
}

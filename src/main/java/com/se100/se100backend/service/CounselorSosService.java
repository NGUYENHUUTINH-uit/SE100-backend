package com.se100.se100backend.service;

import com.se100.se100backend.dto.sos.CounselorSosResponse;
import com.se100.se100backend.entity.User;

import java.util.List;

public interface CounselorSosService {

    /** SOS chưa đóng, mới nhất trước */
    List<CounselorSosResponse> listActive(User counselor);

    CounselorSosResponse getDetail(User counselor, Integer requestId);

    /** "Đã tiếp nhận": gán cho chuyên viên và khóa sự kiện, người đến sau nhận lỗi xung đột */
    CounselorSosResponse acknowledge(User counselor, Integer requestId);
}

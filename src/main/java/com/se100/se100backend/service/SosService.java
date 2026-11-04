package com.se100.se100backend.service;

import com.se100.se100backend.dto.sos.SosResponse;
import com.se100.se100backend.dto.sos.TriggerSosRequest;
import com.se100.se100backend.entity.User;

public interface SosService {

    /**
     * Kích hoạt tín hiệu SOS khẩn cấp (FR-30, NFR-07).
     * Áp dụng chống gửi lặp (idempotent key) và debounce 5s.
     */
    SosResponse triggerSos(User studentUser, TriggerSosRequest request);

    /**
     * Lấy thông tin sự kiện SOS đang hoạt động (chưa đóng) của sinh viên (nếu có).
     */
    SosResponse getActiveSos(User studentUser);

    /**
     * Hủy hoặc đóng sự kiện SOS đang hoạt động của sinh viên (ví dụ: bấm nhầm hoặc đã an toàn).
     */
    SosResponse cancelActiveSos(User studentUser);

    /**
     * Gửi ghi chú bổ sung hoặc báo bấm nhầm/đã an toàn cho sự kiện SOS đang hoạt động.
     */
    SosResponse addNote(User studentUser, com.se100.se100backend.dto.sos.AddSosNoteRequest request);
}

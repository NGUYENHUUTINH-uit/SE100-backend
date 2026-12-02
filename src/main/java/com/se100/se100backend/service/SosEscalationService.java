package com.se100.se100backend.service;

public interface SosEscalationService {

    /** Báo chuyên viên dự phòng cho SOS quá BackupEscalationMinutes chưa ai tiếp nhận. Trả số sự kiện đã báo. */
    int notifyBackupForUnacknowledged();

    /** Đã báo dự phòng mà quá OverdueMinutes vẫn chưa ai nhận: chuyển OVERDUE và báo giám sát. Trả số sự kiện. */
    int escalateOverdueToSupervisor();
}

package com.se100.se100backend.service;

public interface SosEscalationService {

    /** Báo chuyên viên dự phòng cho SOS quá BackupEscalationMinutes chưa ai tiếp nhận. Trả số sự kiện đã báo. */
    int notifyBackupForUnacknowledged();
}

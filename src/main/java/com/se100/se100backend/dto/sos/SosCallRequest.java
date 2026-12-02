package com.se100.se100backend.dto.sos;

import com.se100.se100backend.enums.CallResult;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Ghi kết quả một cuộc gọi tới sinh viên (FR-38, FR-54). */
public record SosCallRequest(
        @NotNull(message = "Chọn kết quả cuộc gọi") CallResult result,
        @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự") String note
) {}

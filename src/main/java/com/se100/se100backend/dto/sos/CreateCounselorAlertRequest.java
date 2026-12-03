package com.se100.se100backend.dto.sos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class CreateCounselorAlertRequest {

    @NotNull(message = "Thiếu mã sinh viên")
    private Integer studentId;

    private Integer profileId;

    private Integer requestId;

    @NotBlank(message = "Ghi lý do cần phối hợp khẩn lúc này")
    @Size(max = 2000)
    private String reason;

    private List<Integer> contactIds;

    private boolean includeSchool;

    @Size(max = 2000)
    private String alternateReason;
}

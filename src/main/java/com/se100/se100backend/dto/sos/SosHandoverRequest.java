package com.se100.se100backend.dto.sos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SosHandoverRequest(
        @NotNull(message = "Chọn người nhận ca") Integer toCounselorId,
        @NotBlank(message = "Ghi tình trạng hiện tại để người nhận nắm được") @Size(max = 2000) String note
) {}

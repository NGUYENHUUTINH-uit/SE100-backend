package com.se100.se100backend.dto.sos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SosFalseRequest(
        @NotBlank(message = "Ghi căn cứ xác định bấm nhầm") @Size(max = 2000) String reason
) {}

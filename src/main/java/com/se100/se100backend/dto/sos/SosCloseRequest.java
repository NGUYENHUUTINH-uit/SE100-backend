package com.se100.se100backend.dto.sos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SosCloseRequest(
        @NotBlank(message = "Ghi kết quả xử lý trước khi kết thúc") @Size(max = 4000) String resolutionNote
) {}

package com.se100.se100backend.dto.supportprofile;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateSupportProfileRequest {

    @NotNull(message = "studentId không được để trống")
    private Integer studentId;

    @Size(max = 4000, message = "Tóm tắt không được vượt quá 4000 ký tự")
    private String summary;

    private Integer linkRequestId;
}

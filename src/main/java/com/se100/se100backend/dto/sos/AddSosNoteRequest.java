package com.se100.se100backend.dto.sos;

import jakarta.validation.constraints.NotBlank;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AddSosNoteRequest {

    @NotBlank(message = "Nội dung ghi chú không được để trống")
    String content;

    Boolean isMisclick;
}


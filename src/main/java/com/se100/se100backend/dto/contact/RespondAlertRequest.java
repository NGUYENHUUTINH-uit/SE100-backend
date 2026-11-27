package com.se100.se100backend.dto.contact;

import com.se100.se100backend.enums.ContactAlertResponseAction;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class RespondAlertRequest {

    @NotNull(message = "Hành động phản hồi không được để trống")
    ContactAlertResponseAction action;
}

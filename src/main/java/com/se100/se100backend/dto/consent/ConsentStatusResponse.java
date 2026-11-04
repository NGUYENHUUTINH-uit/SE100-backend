package com.se100.se100backend.dto.consent;

import com.se100.se100backend.enums.ConsentScope;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ConsentStatusResponse {

    ConsentScope scope;
    boolean granted;
    /** Thời điểm quyết định gần nhất; null nếu chưa từng quyết định */
    LocalDateTime decidedAt;
}

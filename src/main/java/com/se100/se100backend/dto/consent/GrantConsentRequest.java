package com.se100.se100backend.dto.consent;

import com.se100.se100backend.enums.ConsentScope;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.Set;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class GrantConsentRequest {

    /** Các phạm vi sinh viên đồng ý (FR-03): DATA_PURPOSE, WORKING_HOURS, PROFILE_VIEWERS, ALERT_CONDITIONS */
    @NotEmpty(message = "Vui lòng chọn ít nhất một phạm vi")
    Set<ConsentScope> scopes;

    /** Phiên bản chính sách sinh viên đã đọc */
    @Size(max = 50)
    String policyVersion;
}

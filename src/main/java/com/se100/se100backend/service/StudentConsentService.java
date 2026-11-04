package com.se100.se100backend.service;

import com.se100.se100backend.dto.consent.ConsentStatusResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.ConsentScope;

import java.util.List;
import java.util.Set;

/**
 * Chấp thuận phạm vi dữ liệu của sinh viên (FR-03, US02). Chỉ thêm dòng mới, không sửa bản ghi cũ.
 */
public interface StudentConsentService {

    List<ConsentStatusResponse> getStatus(User student);

    List<ConsentStatusResponse> grant(User student, Set<ConsentScope> scopes, String policyVersion);
}

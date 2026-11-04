package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.consent.ConsentStatusResponse;
import com.se100.se100backend.dto.consent.GrantConsentRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.StudentConsentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/students/me/consents")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STUDENT')")
@Tag(name = "Sinh viên - Chấp thuận dữ liệu", description = "FR-03: đồng ý từng phạm vi sử dụng dữ liệu")
public class StudentConsentController {

    private final StudentConsentService consentService;

    @Operation(summary = "Trạng thái 4 phạm vi chấp thuận dữ liệu")
    @GetMapping
    public ResponseEntity<ApiResponse<List<ConsentStatusResponse>>> status(@AuthenticationPrincipal User student) {
        return ResponseEntity.ok(ApiResponse.success(consentService.getStatus(student)));
    }

    @Operation(summary = "Đồng ý các phạm vi dữ liệu (mỗi phạm vi một bản ghi kèm thời điểm)")
    @PostMapping
    public ResponseEntity<ApiResponse<List<ConsentStatusResponse>>> grant(@AuthenticationPrincipal User student,
                                                                          @Valid @RequestBody GrantConsentRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Đã ghi nhận chấp thuận",
                consentService.grant(student, request.getScopes(), request.getPolicyVersion())));
    }
}

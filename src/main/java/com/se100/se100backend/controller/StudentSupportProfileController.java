package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.supportprofile.StudentActiveSupportProfileResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.StudentSupportProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/students/support-profile")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STUDENT')")
@Tag(
        name = "Sinh viên - Hồ sơ hỗ trợ tâm lý",
        description = "Xem thông tin hồ sơ hỗ trợ đang hoạt động và hướng dẫn/bài tập từ chuyên viên (US18, Screen 2.2, SE1-29)"
)
public class StudentSupportProfileController {

    private final StudentSupportProfileService studentSupportProfileService;

    @Operation(summary = "Xem hồ sơ hỗ trợ tâm lý đang hoạt động và hướng dẫn từ chuyên viên")
    @GetMapping
    public ResponseEntity<ApiResponse<StudentActiveSupportProfileResponse>> getActiveProfile(
            @AuthenticationPrincipal User user
    ) {
        StudentActiveSupportProfileResponse response = studentSupportProfileService.getActiveProfile(user);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}

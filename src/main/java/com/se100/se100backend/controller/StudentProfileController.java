package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.profile.StudentProfileResponse;
import com.se100.se100backend.dto.profile.UpdateStudentProfileRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.StudentProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/students/me")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STUDENT')")
@Tag(name = "Sinh viên - Hồ sơ cá nhân", description = "Lấy và cập nhật thông tin cá nhân sinh viên (SE1-18)")
public class StudentProfileController {

    private final StudentProfileService studentProfileService;

    @Operation(summary = "Lấy hồ sơ cá nhân của sinh viên đang đăng nhập")
    @GetMapping
    public ResponseEntity<ApiResponse<StudentProfileResponse>> getProfile(@AuthenticationPrincipal User studentUser) {
        return ResponseEntity.ok(ApiResponse.success(studentProfileService.getProfile(studentUser)));
    }

    @Operation(summary = "Cập nhật thông tin liên lạc cá nhân (SĐT, địa chỉ, ngày sinh, giới tính)")
    @PutMapping
    public ResponseEntity<ApiResponse<StudentProfileResponse>> updateProfile(
            @AuthenticationPrincipal User studentUser,
            @Valid @RequestBody UpdateStudentProfileRequest request) {
        StudentProfileResponse response = studentProfileService.updateProfile(studentUser, request);
        return ResponseEntity.ok(ApiResponse.success("Cập nhật thông tin cá nhân thành công", response));
    }
}

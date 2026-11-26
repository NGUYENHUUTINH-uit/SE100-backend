package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.supportprofile.CounselorProfileDetailResponse;
import com.se100.se100backend.dto.supportprofile.CounselorProfileListItemResponse;
import com.se100.se100backend.dto.supportprofile.CreateSupportProfileRequest;
import com.se100.se100backend.dto.supportprofile.UpdateSupportProfileStatusRequest;
import com.se100.se100backend.dto.supportprofile.UpdateSupportProfileSummaryRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.ProfileStatus;
import com.se100.se100backend.service.CounselorSupportProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/counselor/profiles")
@RequiredArgsConstructor
@PreAuthorize("hasRole('COUNSELOR')")
@Tag(
        name = "Chuyên viên - Quản lý hồ sơ hỗ trợ",
        description = "Danh sách hồ sơ được giao, xem chi tiết, tạo và cập nhật trạng thái, tóm tắt quá trình hỗ trợ (SE1-29)"
)
public class CounselorSupportProfileController {

    private final CounselorSupportProfileService counselorSupportProfileService;

    @Operation(summary = "Danh sách hồ sơ hỗ trợ được giao cho chuyên viên")
    @GetMapping
    public ResponseEntity<ApiResponse<List<CounselorProfileListItemResponse>>> list(
            @AuthenticationPrincipal User user,
            @RequestParam(required = false) ProfileStatus status,
            @RequestParam(required = false) String keyword
    ) {
        List<CounselorProfileListItemResponse> response = counselorSupportProfileService
                .listProfiles(user, status, keyword);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @Operation(summary = "Chi tiết hồ sơ hỗ trợ")
    @GetMapping("/{profileId}")
    public ResponseEntity<ApiResponse<CounselorProfileDetailResponse>> getDetail(
            @AuthenticationPrincipal User user,
            @PathVariable Integer profileId
    ) {
        CounselorProfileDetailResponse response = counselorSupportProfileService
                .getProfileDetail(user, profileId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @Operation(summary = "Tạo mới hồ sơ hỗ trợ cho sinh viên")
    @PostMapping
    public ResponseEntity<ApiResponse<CounselorProfileDetailResponse>> create(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody CreateSupportProfileRequest request
    ) {
        CounselorProfileDetailResponse response = counselorSupportProfileService
                .createProfile(user, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
    }

    @Operation(summary = "Cập nhật tóm tắt quá trình hỗ trợ")
    @PatchMapping("/{profileId}/summary")
    public ResponseEntity<ApiResponse<CounselorProfileDetailResponse>> updateSummary(
            @AuthenticationPrincipal User user,
            @PathVariable Integer profileId,
            @Valid @RequestBody UpdateSupportProfileSummaryRequest request
    ) {
        CounselorProfileDetailResponse response = counselorSupportProfileService
                .updateSummary(user, profileId, request);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @Operation(summary = "Cập nhật trạng thái và kết thúc/mở lại hồ sơ hỗ trợ")
    @PatchMapping("/{profileId}/status")
    public ResponseEntity<ApiResponse<CounselorProfileDetailResponse>> updateStatus(
            @AuthenticationPrincipal User user,
            @PathVariable Integer profileId,
            @Valid @RequestBody UpdateSupportProfileStatusRequest request
    ) {
        CounselorProfileDetailResponse response = counselorSupportProfileService
                .updateStatus(user, profileId, request);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}

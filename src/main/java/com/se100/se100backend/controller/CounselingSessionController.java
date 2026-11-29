package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.session.SaveSessionRequest;
import com.se100.se100backend.dto.session.SessionWorkspaceResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.CounselingSessionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/counselor/appointments/{appointmentId}/session")
@RequiredArgsConstructor
@PreAuthorize("hasRole('COUNSELOR')")
@Tag(name = "Chuyên viên - Ghi nhận phiên tham vấn", description = "US16, FR-23, FR-24, FR-25: xem và lưu phiên bản ghi chú tham vấn (SE1-33)")
public class CounselingSessionController {

    private final CounselingSessionService counselingSessionService;

    @Operation(summary = "Xem không gian phiên tham vấn, lịch sử phiên bản ghi chú và kế hoạch theo dõi")
    @GetMapping
    public ResponseEntity<ApiResponse<SessionWorkspaceResponse>> getWorkspace(
            @AuthenticationPrincipal User counselor,
            @PathVariable Integer appointmentId) {
        return ResponseEntity.ok(ApiResponse.success(counselingSessionService.getWorkspace(counselor, appointmentId)));
    }

    @Operation(summary = "Lưu phiên tham vấn (lần đầu tạo phiên & hoàn thành lịch hẹn; các lần sau tạo phiên bản mới không ghi đè)")
    @PostMapping
    public ResponseEntity<ApiResponse<SessionWorkspaceResponse>> saveSession(
            @AuthenticationPrincipal User counselor,
            @PathVariable Integer appointmentId,
            @Valid @RequestBody SaveSessionRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Đã lưu phiên tham vấn thành công",
                counselingSessionService.saveSession(counselor, appointmentId, request)));
    }
}

package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.survey.CreateSurveyRequest;
import com.se100.se100backend.dto.survey.SurveyResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.SurveyService;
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
@RequestMapping("/api/v1/surveys")
@RequiredArgsConstructor
@Tag(name = "Khảo sát sức khỏe tâm lý", description = "Quản lý bộ khảo sát, phê duyệt và lấy đề khảo sát (SE1-24)")
public class SurveyController {

    private final SurveyService surveyService;

    @Operation(summary = "Tạo bộ khảo sát mới ở trạng thái bản nháp (Admin / Chuyên viên)",
            description = "Chỉ lưu ở trạng thái bản nháp (isApproved = false). Chưa hiển thị cho sinh viên làm.")
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'COUNSELOR')")
    public ResponseEntity<ApiResponse<SurveyResponse>> createSurvey(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody CreateSurveyRequest request) {
        SurveyResponse response = surveyService.createSurvey(user, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.<SurveyResponse>builder()
                        .code(HttpStatus.CREATED.value())
                        .message("Đã tạo bộ khảo sát bản nháp")
                        .data(response)
                        .build());
    }

    @Operation(summary = "Phê duyệt bộ khảo sát (CHỈ Chuyên viên tâm lý)",
            description = "Quyết định số 4: Chỉ Chuyên viên tâm lý có thẩm quyền phê duyệt bộ khảo sát.")
    @PutMapping("/{surveyId}/approve")
    @PreAuthorize("hasRole('COUNSELOR')")
    public ResponseEntity<ApiResponse<SurveyResponse>> approveSurvey(
            @AuthenticationPrincipal User user,
            @PathVariable Integer surveyId) {
        SurveyResponse response = surveyService.approveSurvey(user, surveyId);
        return ResponseEntity.ok(ApiResponse.success("Đã phê duyệt bộ khảo sát thành công", response));
    }

    @Operation(summary = "Kích hoạt phiên bản hoạt động chính thức (Admin / Chuyên viên)",
            description = "Chỉ kích hoạt được khi bộ đề đã được phê duyệt. Tự động tắt kích hoạt các phiên bản cũ.")
    @PutMapping("/{surveyId}/activate")
    @PreAuthorize("hasAnyRole('ADMIN', 'COUNSELOR')")
    public ResponseEntity<ApiResponse<SurveyResponse>> activateSurvey(
            @AuthenticationPrincipal User user,
            @PathVariable Integer surveyId) {
        SurveyResponse response = surveyService.activateSurvey(user, surveyId);
        return ResponseEntity.ok(ApiResponse.success("Đã kích hoạt phiên bản bộ khảo sát", response));
    }

    @Operation(summary = "Danh sách toàn bộ các bộ khảo sát (Admin / Chuyên viên)",
            description = "Hiển thị cả bản nháp, bản chờ duyệt và bản đã duyệt.")
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'COUNSELOR')")
    public ResponseEntity<ApiResponse<List<SurveyResponse>>> listAllSurveys(
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(ApiResponse.success(surveyService.listAllSurveys(user)));
    }

    @Operation(summary = "Danh sách các bộ khảo sát đang hoạt động đã phê duyệt (dành cho sinh viên)")
    @GetMapping("/active")
    @PreAuthorize("hasAnyRole('STUDENT', 'COUNSELOR', 'ADMIN')")
    public ResponseEntity<ApiResponse<List<SurveyResponse>>> listActiveSurveys() {
        return ResponseEntity.ok(ApiResponse.success(surveyService.listActiveSurveysForStudent()));
    }

    @Operation(summary = "Lấy bộ khảo sát hoạt động chính thức mặc định cho sinh viên làm bài")
    @GetMapping("/active/primary")
    @PreAuthorize("hasAnyRole('STUDENT', 'COUNSELOR', 'ADMIN')")
    public ResponseEntity<ApiResponse<SurveyResponse>> getActivePrimarySurvey() {
        return ResponseEntity.ok(ApiResponse.success(surveyService.getActiveSurveyForStudent()));
    }

    @Operation(summary = "Chi tiết bộ khảo sát theo ID")
    @GetMapping("/{surveyId}")
    @PreAuthorize("hasAnyRole('STUDENT', 'COUNSELOR', 'ADMIN')")
    public ResponseEntity<ApiResponse<SurveyResponse>> getSurveyDetail(
            @AuthenticationPrincipal User user,
            @PathVariable Integer surveyId) {
        return ResponseEntity.ok(ApiResponse.success(surveyService.getSurveyDetail(user, surveyId)));
    }
}

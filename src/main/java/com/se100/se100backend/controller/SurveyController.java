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

    @Operation(summary = "Chỉnh sửa bộ khảo sát bản nháp (Admin / Chuyên viên)",
            description = "Chỉ cho phép chỉnh sửa bộ khảo sát chưa được phê duyệt.")
    @PutMapping("/{surveyId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'COUNSELOR')")
    public ResponseEntity<ApiResponse<SurveyResponse>> updateSurvey(
            @AuthenticationPrincipal User user,
            @PathVariable Integer surveyId,
            @Valid @RequestBody CreateSurveyRequest request) {
        SurveyResponse response = surveyService.updateSurvey(user, surveyId, request);
        return ResponseEntity.ok(ApiResponse.success("Đã cập nhật bộ khảo sát bản nháp", response));
    }

    @Operation(summary = "Xóa mềm bộ khảo sát (Admin / Chuyên viên)",
            description = "Không cho phép xóa bộ khảo sát đang kích hoạt.")
    @DeleteMapping("/{surveyId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'COUNSELOR')")
    public ResponseEntity<ApiResponse<Void>> deleteSurvey(
            @AuthenticationPrincipal User user,
            @PathVariable Integer surveyId) {
        surveyService.deleteSurvey(user, surveyId);
        return ResponseEntity.ok(ApiResponse.success("Đã xóa bộ khảo sát", null));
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

    @Operation(summary = "Kích hoạt bộ khảo sát duy nhất toàn hệ thống (CHỈ Quản trị viên)",
            description = "Phương án A: Chỉ Quản trị viên có quyền kích hoạt bộ đã duyệt. Tự động tắt kích hoạt bộ khác đang hoạt động.")
    @PutMapping("/{surveyId}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<SurveyResponse>> activateSurvey(
            @AuthenticationPrincipal User user,
            @PathVariable Integer surveyId) {
        SurveyResponse response = surveyService.activateSurvey(user, surveyId);
        return ResponseEntity.ok(ApiResponse.success("Đã kích hoạt bộ khảo sát", response));
    }

    @Operation(summary = "Tắt kích hoạt bộ khảo sát (CHỈ Quản trị viên)",
            description = "Phương án A: Chỉ Quản trị viên có quyền tắt kích hoạt bộ khảo sát.")
    @PutMapping("/{surveyId}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<SurveyResponse>> deactivateSurvey(
            @AuthenticationPrincipal User user,
            @PathVariable Integer surveyId) {
        SurveyResponse response = surveyService.deactivateSurvey(user, surveyId);
        return ResponseEntity.ok(ApiResponse.success("Đã tắt kích hoạt bộ khảo sát", response));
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

    // =========================================================================
    // SE1-25 & SE1-26: THỰC HIỆN KHẢO SÁT & XEM KẾT QUẢ KHẢO SÁT
    // =========================================================================

    @Operation(summary = "Sinh viên nộp phiếu khảo sát (SE1-25, UC-KS02)",
            description = "Hệ thống tự động chấm điểm và đánh giá phân loại. Thiếu câu bắt buộc sẽ lưu trạng thái INCOMPLETE.")
    @PostMapping("/submit")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<com.se100.se100backend.dto.survey.SurveyResultResponse>> submitSurvey(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody com.se100.se100backend.dto.survey.SubmitSurveyRequest request) {
        com.se100.se100backend.dto.survey.SurveyResultResponse response = surveyService.submitSurvey(user, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.<com.se100.se100backend.dto.survey.SurveyResultResponse>builder()
                        .code(HttpStatus.CREATED.value())
                        .message("Nộp phiếu khảo sát thành công")
                        .data(response)
                        .build());
    }

    @Operation(summary = "Sinh viên xem kết quả khảo sát mới nhất của mình (SE1-26, UC-KS03)")
    @GetMapping("/results/my-latest")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<com.se100.se100backend.dto.survey.SurveyResultResponse>> getMyLatestResult(
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(ApiResponse.success(surveyService.getMyLatestResult(user)));
    }

    @Operation(summary = "Sinh viên xem lịch sử các lần khảo sát của mình (SE1-26)")
    @GetMapping("/results/my-history")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<List<com.se100.se100backend.dto.survey.SurveyResultResponse>>> getMyResultsHistory(
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(ApiResponse.success(surveyService.getMyResultsHistory(user)));
    }

    // Kết quả khảo sát là dữ liệu tâm lý: chỉ chuyên viên xem, quản trị viên không truy cập (9.1)
    @Operation(summary = "Danh sách toàn bộ kết quả khảo sát của sinh viên (Chuyên viên - SE1-26)",
            description = "Hỗ trợ lọc theo bộ khảo sát, trạng thái (COMPLETE/INCOMPLETE) và từ khóa (MSSV, họ tên, tên khảo sát).")
    @GetMapping("/results")
    @PreAuthorize("hasRole('COUNSELOR')")
    public ResponseEntity<ApiResponse<List<com.se100.se100backend.dto.survey.SurveyResultResponse>>> listAllResults(
            @AuthenticationPrincipal User user,
            @RequestParam(required = false) Integer surveyId,
            @RequestParam(required = false) com.se100.se100backend.enums.SurveyResultStatus status,
            @RequestParam(required = false) String keyword) {
        return ResponseEntity.ok(ApiResponse.success(
                surveyService.listAllResultsForStaff(user, surveyId, status, keyword)));
    }

    @Operation(summary = "Chuyên viên xem kết quả khảo sát của một sinh viên (SE1-26)")
    @GetMapping("/results/students/{studentId}")
    @PreAuthorize("hasRole('COUNSELOR')")
    public ResponseEntity<ApiResponse<List<com.se100.se100backend.dto.survey.SurveyResultResponse>>> getStudentResults(
            @AuthenticationPrincipal User user,
            @PathVariable Integer studentId) {
        return ResponseEntity.ok(ApiResponse.success(surveyService.getStudentResultsForCounselor(user, studentId)));
    }

    @Operation(summary = "Xem chi tiết một phiếu kết quả khảo sát theo ID (SE1-26)")
    @GetMapping("/results/{resultId}")
    @PreAuthorize("hasAnyRole('STUDENT', 'COUNSELOR')")
    public ResponseEntity<ApiResponse<com.se100.se100backend.dto.survey.SurveyResultResponse>> getResultDetail(
            @AuthenticationPrincipal User user,
            @PathVariable Integer resultId) {
        return ResponseEntity.ok(ApiResponse.success(surveyService.getResultDetail(user, resultId)));
    }
}

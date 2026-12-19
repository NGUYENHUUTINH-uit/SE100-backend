package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.rating.CounselorRatingSummaryResponse;
import com.se100.se100backend.dto.rating.RatingItemResponse;
import com.se100.se100backend.dto.rating.SubmitRatingRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.CounselorRatingService;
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
@RequiredArgsConstructor
@Tag(name = "Đánh giá chuyên viên", description = "Sinh viên đánh giá 1-5 sao sau lịch hẹn/yêu cầu/SOS; chuyên viên và quản trị viên xem tổng hợp")
public class CounselorRatingController {

    private final CounselorRatingService ratingService;

    @Operation(summary = "Sinh viên gửi đánh giá 1-5 sao cho chuyên viên")
    @PostMapping("/api/v1/ratings")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<RatingItemResponse>> submitRating(
            @AuthenticationPrincipal User student,
            @Valid @RequestBody SubmitRatingRequest request
    ) {
        RatingItemResponse response = ratingService.submitRating(student, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.<RatingItemResponse>builder()
                        .code(HttpStatus.CREATED.value())
                        .message("Cảm ơn bạn đã gửi đánh giá")
                        .data(response)
                        .build());
    }

    @Operation(summary = "Danh sách đánh giá đã gửi của sinh viên hiện tại")
    @GetMapping("/api/v1/ratings/my")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<List<RatingItemResponse>>> myRatings(@AuthenticationPrincipal User student) {
        return ResponseEntity.ok(ApiResponse.success(ratingService.getMyRatings(student)));
    }

    @Operation(summary = "Chuyên viên xem tổng hợp đánh giá từ sinh viên (kèm họ tên và MSSV)")
    @GetMapping("/api/v1/counselor/ratings/me")
    @PreAuthorize("hasRole('COUNSELOR')")
    public ResponseEntity<ApiResponse<CounselorRatingSummaryResponse>> myCounselorRatings(
            @AuthenticationPrincipal User counselor
    ) {
        return ResponseEntity.ok(ApiResponse.success(ratingService.getMyCounselorRatings(counselor)));
    }

    @Operation(summary = "Quản trị viên xem tổng hợp đánh giá của một chuyên viên (kèm họ tên và MSSV)")
    @GetMapping("/api/v1/admin/counselors/{counselorId}/ratings")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<CounselorRatingSummaryResponse>> counselorRatingsForAdmin(
            @PathVariable Integer counselorId
    ) {
        return ResponseEntity.ok(ApiResponse.success(ratingService.getCounselorRatingsForAdmin(counselorId)));
    }
}

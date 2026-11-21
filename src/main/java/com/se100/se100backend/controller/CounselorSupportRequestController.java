package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.support.CounselorSupportRequestResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.IssueGroup;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.service.CounselorSupportRequestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/counselor/support-requests")
@RequiredArgsConstructor
@PreAuthorize("hasRole('COUNSELOR')")
@Tag(
        name = "Chuyên viên - Tiếp nhận yêu cầu hỗ trợ",
        description = "Danh sách yêu cầu chờ tiếp nhận và tự nhận yêu cầu hỗ trợ (SE1-28, SE1-67)"
)
public class CounselorSupportRequestController {

    private final CounselorSupportRequestService counselorSupportRequestService;

    @Operation(
            summary = "Danh sách yêu cầu hỗ trợ cho chuyên viên",
            description = "Hỗ trợ lọc theo trạng thái, nhóm vấn đề, phạm vi phụ trách (all/unassigned/mine) và từ khóa."
    )
    @GetMapping
    public ResponseEntity<ApiResponse<List<CounselorSupportRequestResponse>>> list(
            @AuthenticationPrincipal User user,
            @RequestParam(required = false) RequestStatus status,
            @RequestParam(required = false) IssueGroup issueGroup,
            @RequestParam(required = false) String assignedScope,
            @RequestParam(required = false) String keyword
    ) {
        List<CounselorSupportRequestResponse> response = counselorSupportRequestService
                .listSupportRequests(user, status, issueGroup, assignedScope, keyword);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @Operation(summary = "Chi tiết yêu cầu hỗ trợ cho chuyên viên")
    @GetMapping("/{requestId}")
    public ResponseEntity<ApiResponse<CounselorSupportRequestResponse>> getDetail(
            @AuthenticationPrincipal User user,
            @PathVariable Integer requestId
    ) {
        CounselorSupportRequestResponse response = counselorSupportRequestService
                .getSupportRequestDetail(user, requestId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @Operation(
            summary = "Chuyên viên tự tiếp nhận yêu cầu hỗ trợ từ danh sách chung",
            description = "Cập nhật trạng thái sang ACKNOWLEDGED, gắn ID chuyên viên đang đăng nhập và thời điểm tiếp nhận."
    )
    @PostMapping("/{requestId}/acknowledge")
    public ResponseEntity<ApiResponse<CounselorSupportRequestResponse>> acknowledge(
            @AuthenticationPrincipal User user,
            @PathVariable Integer requestId
    ) {
        CounselorSupportRequestResponse response = counselorSupportRequestService
                .acknowledgeRequest(user, requestId);
        return ResponseEntity.ok(ApiResponse.success("Đã tiếp nhận yêu cầu hỗ trợ thành công", response));
    }
}

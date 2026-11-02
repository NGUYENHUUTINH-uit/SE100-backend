package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.support.CreateSupportRequest;
import com.se100.se100backend.dto.support.SupportRequestResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.SupportRequestService;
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
@RequestMapping("/api/v1/support-requests")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STUDENT')")
@Tag(name = "Sinh viên - Yêu cầu hỗ trợ", description = "Tạo và theo dõi tiến trình yêu cầu hỗ trợ phi khẩn cấp")
public class SupportRequestController {

    private final SupportRequestService supportRequestService;

    @Operation(summary = "Tạo yêu cầu hỗ trợ mới (cấp mã theo dõi duy nhất)")
    @PostMapping
    public ResponseEntity<ApiResponse<SupportRequestResponse>> create(
            @AuthenticationPrincipal User student,
            @Valid @RequestBody CreateSupportRequest request
    ) {
        SupportRequestResponse response = supportRequestService.createRequest(student, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.<SupportRequestResponse>builder()
                        .code(HttpStatus.CREATED.value())
                        .message("Gửi yêu cầu hỗ trợ thành công")
                        .data(response)
                        .build());
    }

    @Operation(summary = "Lấy danh sách yêu cầu hỗ trợ của sinh viên đang đăng nhập")
    @GetMapping
    public ResponseEntity<ApiResponse<List<SupportRequestResponse>>> list(
            @AuthenticationPrincipal User student
    ) {
        List<SupportRequestResponse> response = supportRequestService.listMyRequests(student);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}


package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.admin.PageResponse;
import com.se100.se100backend.dto.admin.SystemLogResponse;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.service.AdminSystemLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/system-logs")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Quản trị - Nhật ký thao tác", description = "FR-50, NFR-03: tra cứu System_Logs (chỉ đọc)")
public class AdminSystemLogController {

    private final AdminSystemLogService systemLogService;

    @Operation(summary = "Tra cứu nhật ký, mới nhất trước")
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<SystemLogResponse>>> search(
            @Parameter(description = "Một phần username; 'system' = dòng do hệ thống ghi") @RequestParam(required = false) String username,
            @RequestParam(required = false) String action,
            @Parameter(description = "SUCCESS / DENIED") @RequestParam(required = false) LogResult result,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(ApiResponse.success(systemLogService.search(username, action, result, from, to, page, size)));
    }

    @Operation(summary = "Các mã thao tác đã có trong nhật ký (cho bộ lọc)")
    @GetMapping("/actions")
    public ResponseEntity<ApiResponse<List<String>>> actions() {
        return ResponseEntity.ok(ApiResponse.success(systemLogService.listActions()));
    }
}

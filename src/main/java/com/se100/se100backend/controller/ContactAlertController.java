package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.contact.ContactAlertDetailResponse;
import com.se100.se100backend.dto.contact.ContactAlertsListResponse;
import com.se100.se100backend.dto.contact.RespondAlertRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.ContactAlertService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/contacts/alerts")
@RequiredArgsConstructor
@PreAuthorize("hasRole('CONTACT')")
@Tag(name = "Người liên hệ - Cảnh báo khẩn cấp", description = "Xem danh sách, chi tiết và phản hồi cảnh báo SOS (SE1-72)")
public class ContactAlertController {

    private final ContactAlertService contactAlertService;

    @Operation(summary = "Danh sách cảnh báo SOS của người liên hệ đang đăng nhập (không trả tọa độ)")
    @GetMapping
    public ResponseEntity<ApiResponse<ContactAlertsListResponse>> getAlerts(
            @AuthenticationPrincipal User contactUser,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.success(contactAlertService.getAlerts(contactUser, page, size)));
    }

    @Operation(summary = "Chi tiết một cảnh báo (mở lần đầu tự động ghi nhận recipientAck; chỉ trả tọa độ nếu còn quyền)")
    @GetMapping("/{alertId}")
    public ResponseEntity<ApiResponse<ContactAlertDetailResponse>> getAlertDetail(
            @AuthenticationPrincipal User contactUser,
            @PathVariable Integer alertId
    ) {
        return ResponseEntity.ok(ApiResponse.success(contactAlertService.getAlertDetail(contactUser, alertId)));
    }

    @Operation(summary = "Phản hồi cảnh báo (ACKNOWLEDGED | CAN_HELP | CANNOT_HELP)")
    @PostMapping("/{alertId}/respond")
    public ResponseEntity<ApiResponse<ContactAlertDetailResponse>> respond(
            @AuthenticationPrincipal User contactUser,
            @PathVariable Integer alertId,
            @Valid @RequestBody RespondAlertRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                "Đã ghi nhận phản hồi cảnh báo",
                contactAlertService.respond(contactUser, alertId, request.getAction())
        ));
    }
}

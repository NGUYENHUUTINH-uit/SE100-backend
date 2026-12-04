package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.contact.ConsentHistoryResponse;
import com.se100.se100backend.dto.contact.ContactInvitationResponse;
import com.se100.se100backend.dto.contact.CreateContactInvitationRequest;
import com.se100.se100backend.dto.contact.InvitationCodeResponse;
import com.se100.se100backend.dto.contact.UpdateAlertPermissionRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.ContactInvitationService;
import com.se100.se100backend.service.SharingPermissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/students/me/contacts")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STUDENT')")
@Tag(name = "Sinh viên - Người liên hệ khẩn cấp", description = "Mời người liên hệ và quản lý lời mời")
public class StudentContactController {

    private final ContactInvitationService contactInvitationService;
    private final SharingPermissionService sharingPermissionService;

    @Operation(summary = "Danh sách người liên hệ và lời mời (PENDING / ACCEPTED / EXPIRED)")
    @GetMapping
    public ResponseEntity<ApiResponse<List<ContactInvitationResponse>>> list(@AuthenticationPrincipal User student) {
        return ResponseEntity.ok(ApiResponse.success(contactInvitationService.listForStudent(student)));
    }

    @Operation(summary = "Mời người liên hệ (tối đa 2). Trả về mã OTP để sinh viên chuyển cho người được mời",
            description = "Lời mời có hạn 3 ngày, mã OTP có hạn 15 phút và chỉ hiện trong response này.")
    @PostMapping("/invitations")
    public ResponseEntity<ApiResponse<InvitationCodeResponse>> invite(@AuthenticationPrincipal User student,
                                                                      @Valid @RequestBody CreateContactInvitationRequest request) {
        InvitationCodeResponse response = contactInvitationService.invite(student, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.<InvitationCodeResponse>builder()
                        .code(HttpStatus.CREATED.value())
                        .message("Đã tạo lời mời")
                        .data(response)
                        .build());
    }

    @Operation(summary = "Tạo mã OTP mới cho lời mời đang chờ (mã cũ mất hiệu lực)")
    @PostMapping("/invitations/{contactId}/code")
    public ResponseEntity<ApiResponse<InvitationCodeResponse>> newCode(@AuthenticationPrincipal User student,
                                                                       @PathVariable Integer contactId) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success("Đã tạo mã mới", contactInvitationService.regenerateCode(student, contactId)));
    }

    @Operation(summary = "Thu hồi lời mời chưa được chấp nhận")
    @DeleteMapping("/invitations/{contactId}")
    public ResponseEntity<ApiResponse<Void>> revoke(@AuthenticationPrincipal User student,
                                                    @PathVariable Integer contactId) {
        contactInvitationService.revoke(student, contactId);
        return ResponseEntity.ok(ApiResponse.success("Đã thu hồi lời mời", null));
    }

    @Operation(summary = "Xóa người liên hệ (đã chấp nhận hoặc lời mời đang chờ)",
            description = "Người đã chấp nhận: thu hồi quyền nhận cảnh báo, hủy cảnh báo đang chờ gửi rồi xóa. "
                    + "Lời mời đang chờ: thu hồi lời mời. Sau khi xóa, sinh viên có thể mời người khác vào vị trí ưu tiên này.")
    @DeleteMapping("/{contactId}")
    public ResponseEntity<ApiResponse<Void>> remove(@AuthenticationPrincipal User student,
                                                    @PathVariable Integer contactId) {
        sharingPermissionService.removeContact(student, contactId);
        return ResponseEntity.ok(ApiResponse.success("Đã xóa người liên hệ", null));
    }

    @Operation(summary = "Bật / tắt quyền nhận cảnh báo SOS của một người liên hệ đã chấp nhận lời mời",
            description = "Mỗi lần đổi trạng thái được ghi vào lịch sử. Tắt quyền thì các cảnh báo đang chờ gửi tới người này bị hủy (FR-08, FR-09).")
    @PutMapping("/{contactId}/alert-permission")
    public ResponseEntity<ApiResponse<ContactInvitationResponse>> setAlertPermission(@AuthenticationPrincipal User student,
                                                                                      @PathVariable Integer contactId,
                                                                                      @Valid @RequestBody UpdateAlertPermissionRequest request) {
        ContactInvitationResponse response = sharingPermissionService.setAlertPermission(student, contactId, request.getEnabled());
        return ResponseEntity.ok(ApiResponse.success(
                request.getEnabled() ? "Đã cấp quyền nhận cảnh báo" : "Đã thu hồi quyền nhận cảnh báo", response));
    }

    @Operation(summary = "Lịch sử cấp / thu hồi quyền nhận cảnh báo của một người liên hệ (mới nhất trước)")
    @GetMapping("/{contactId}/consent-history")
    public ResponseEntity<ApiResponse<List<ConsentHistoryResponse>>> consentHistory(@AuthenticationPrincipal User student,
                                                                                    @PathVariable Integer contactId) {
        return ResponseEntity.ok(ApiResponse.success(sharingPermissionService.history(student, contactId)));
    }
}

package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.contact.ContactInvitationResponse;
import com.se100.se100backend.dto.contact.CreateContactInvitationRequest;
import com.se100.se100backend.dto.contact.InvitationCodeResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.ContactInvitationService;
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
}

package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.LinkedStudentResponse;
import com.se100.se100backend.dto.contact.AcceptInvitationRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.ContactInvitationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/contacts/me")
@RequiredArgsConstructor
@PreAuthorize("hasRole('CONTACT')")
@Tag(name = "Người liên hệ", description = "Cổng phản hồi của người liên hệ khẩn cấp")
public class ContactPortalController {

    private final ContactInvitationService contactInvitationService;

    @Operation(summary = "Chấp nhận thêm lời mời bằng mã OTP (khi đã có tài khoản, ví dụ phụ huynh có hai con)")
    @PostMapping("/invitations/accept")
    public ResponseEntity<ApiResponse<List<LinkedStudentResponse>>> accept(@AuthenticationPrincipal User contact,
                                                                           @Valid @RequestBody AcceptInvitationRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Đã chấp nhận lời mời",
                contactInvitationService.acceptInvitation(contact, request.getInvitationCode())));
    }

    @Operation(summary = "Danh sách sinh viên mà mình đang là người liên hệ (thông tin tối thiểu, kèm trạng thái quyền nhận cảnh báo)")
    @GetMapping("/students")
    public ResponseEntity<ApiResponse<List<LinkedStudentResponse>>> linkedStudents(@AuthenticationPrincipal User contact) {
        return ResponseEntity.ok(ApiResponse.success(contactInvitationService.listLinkedStudents(contact)));
    }
}

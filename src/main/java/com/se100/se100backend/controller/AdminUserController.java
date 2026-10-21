package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.admin.*;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.service.AdminUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin - Quản lý tài khoản", description = "Chỉ dành cho Quản trị viên")
public class AdminUserController {

    private final AdminUserService adminUserService;

    @Operation(summary = "Danh sách tài khoản, lọc theo loại tài khoản (role), trạng thái và từ khóa",
            description = "Từ khóa khớp username, họ tên, MSSV hoặc email sinh viên. "
                    + "Sắp xếp được theo: userId, username, role, status, createdAt, updatedAt. Tối đa 100 dòng/trang.")
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<UserSummaryResponse>>> search(
            @Parameter(description = "STUDENT / COUNSELOR / ADMIN / CONTACT") @RequestParam(required = false) UserRole role,
            @Parameter(description = "PENDING / ACTIVE / LOCKED / SUSPENDED") @RequestParam(required = false) UserStatus status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "false") boolean includeDeleted,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        AdminUserService.UserFilter filter = new AdminUserService.UserFilter(role, status, keyword, includeDeleted);
        return ResponseEntity.ok(ApiResponse.success(adminUserService.search(filter, pageable)));
    }

    @Operation(summary = "Thống kê số tài khoản theo loại tài khoản × trạng thái")
    @GetMapping("/stats")
    public ResponseEntity<ApiResponse<UserStatsResponse>> stats() {
        return ResponseEntity.ok(ApiResponse.success(adminUserService.getStats()));
    }

    @Operation(summary = "Chi tiết tài khoản (kèm hồ sơ chuyên viên / sinh viên / liên kết người liên hệ)")
    @GetMapping("/{userId}")
    public ResponseEntity<ApiResponse<UserDetailResponse>> detail(@AuthenticationPrincipal User admin,
                                                                  @PathVariable Integer userId) {
        return ResponseEntity.ok(ApiResponse.success(adminUserService.getDetail(admin, userId)));
    }

    @Operation(summary = "Tạo tài khoản nhân sự (COUNSELOR / ADMIN) với mật khẩu tạm",
            description = "Mật khẩu tạm chỉ trả về một lần trong response này.")
    @PostMapping("/staff")
    public ResponseEntity<ApiResponse<TemporaryPasswordResponse>> createStaff(@AuthenticationPrincipal User admin,
                                                                              @Valid @RequestBody CreateStaffAccountRequest request) {
        TemporaryPasswordResponse response = adminUserService.createStaffAccount(admin, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.<TemporaryPasswordResponse>builder()
                        .code(HttpStatus.CREATED.value())
                        .message("Tạo tài khoản thành công")
                        .data(response)
                        .build());
    }

    @Operation(summary = "Kích hoạt / khóa / tạm ngưng / mở khóa tài khoản (bắt buộc lý do)",
            description = "Khóa hoặc tạm ngưng sẽ thu hồi mọi phiên đăng nhập của tài khoản đó ngay lập tức.")
    @PatchMapping("/{userId}/status")
    public ResponseEntity<ApiResponse<UserDetailResponse>> updateStatus(@AuthenticationPrincipal User admin,
                                                                        @PathVariable Integer userId,
                                                                        @Valid @RequestBody UpdateAccountStatusRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Cập nhật trạng thái thành công",
                adminUserService.updateStatus(admin, userId, request)));
    }

    @Operation(summary = "Đặt lại mật khẩu: sinh mật khẩu tạm và đăng xuất mọi thiết bị của tài khoản đó")
    @PostMapping("/{userId}/reset-password")
    public ResponseEntity<ApiResponse<TemporaryPasswordResponse>> resetPassword(@AuthenticationPrincipal User admin,
                                                                                @PathVariable Integer userId,
                                                                                @Valid @RequestBody AccountActionRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success("Đặt lại mật khẩu thành công",
                        adminUserService.resetPassword(admin, userId, request)));
    }

    @Operation(summary = "Xóa mềm tài khoản (bắt buộc lý do)",
            description = "Chỉ gán DeletedAt để lưu trữ, dữ liệu không bị xóa khỏi DB (BR-10). Gỡ luôn FCM token của tài khoản.")
    @DeleteMapping("/{userId}")
    public ResponseEntity<ApiResponse<Void>> delete(@AuthenticationPrincipal User admin,
                                                    @PathVariable Integer userId,
                                                    @Valid @RequestBody AccountActionRequest request) {
        adminUserService.softDelete(admin, userId, request);
        return ResponseEntity.ok(ApiResponse.success("Đã xóa tài khoản", null));
    }
}

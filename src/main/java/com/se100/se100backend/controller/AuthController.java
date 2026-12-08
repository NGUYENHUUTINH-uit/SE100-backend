package com.se100.se100backend.controller;

import com.se100.se100backend.dto.*;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Các API xác thực và phân quyền người dùng")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @Operation(summary = "Kiểm tra trạng thái kết nối backend (Public)")
    @GetMapping("/ping")
    public ResponseEntity<ApiResponse<String>> ping() {
        return ResponseEntity.ok(ApiResponse.success("Hệ thống Hỗ trợ tâm lý & SOS sinh viên SE100 Backend đang hoạt động!"));
    }

    @Operation(summary = "Đăng ký sinh viên - bước 1: đối chiếu danh sách trường và gửi mã OTP về email trường",
            description = "Gọi lại với cùng MSSV + email để gửi lại mã (tối thiểu 60 giây giữa hai lần).")
    @PostMapping("/register")
    public ResponseEntity<ApiResponse<RegisterResponse>> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Đã gửi mã xác minh tới email trường",
                authService.register(request)));
    }

    @Operation(summary = "Đăng ký sinh viên - bước 2: nhập mã OTP, đặt mật khẩu, đồng ý 4 phạm vi dữ liệu, kích hoạt và đăng nhập")
    @PostMapping("/register/verify")
    public ResponseEntity<ApiResponse<LoginResponse>> verifyRegistration(@Valid @RequestBody VerifyRegistrationRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Kích hoạt tài khoản thành công",
                authService.verifyRegistration(request)));
    }

    @Operation(summary = "Quên mật khẩu - bước 1: đối chiếu MSSV + email trường và gửi OTP qua email",
            description = "Gọi lại với cùng MSSV + email để gửi lại mã (tối thiểu 60 giây giữa hai lần).")
    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<ForgotPasswordResponse>> requestPasswordReset(@Valid @RequestBody ForgotPasswordRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Đã gửi mã OTP khôi phục mật khẩu tới email trường",
                authService.requestPasswordReset(request)));
    }

    @Operation(summary = "Quên mật khẩu - bước 2: xác minh OTP 6 số và cấp reset token dùng một lần")
    @PostMapping("/forgot-password/verify")
    public ResponseEntity<ApiResponse<VerifyPasswordResetOtpResponse>> verifyPasswordResetOtp(
            @Valid @RequestBody VerifyPasswordResetOtpRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Xác thực mã OTP thành công",
                authService.verifyPasswordResetOtp(request)));
    }

    @Operation(summary = "Quên mật khẩu - bước 3: đặt lại mật khẩu mới (tuỳ chọn đăng xuất khỏi mọi thiết bị)")
    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.success("Đặt lại mật khẩu thành công, vui lòng đăng nhập lại", null));
    }

    @Operation(summary = "Đăng nhập hệ thống (Sinh viên, Chuyên viên, Người liên hệ, Quản trị viên)")
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<LoginResponse>> login(@Valid @RequestBody LoginRequest request) {
        LoginResponse response = authService.login(request);
        return ResponseEntity.ok(ApiResponse.success("Đăng nhập thành công", response));
    }

    @Operation(summary = "Đăng nhập cổng nhân sự (chỉ Chuyên viên và Quản trị viên)")
    @PostMapping("/staff/login")
    public ResponseEntity<ApiResponse<LoginResponse>> staffLogin(@Valid @RequestBody LoginRequest request) {
        LoginResponse response = authService.staffLogin(request);
        return ResponseEntity.ok(ApiResponse.success("Đăng nhập thành công", response));
    }

    @Operation(summary = "Đăng nhập app sinh viên bằng MSSV hoặc email trường (có thể gửi kèm FCM token)")
    @PostMapping("/student/login")
    public ResponseEntity<ApiResponse<LoginResponse>> studentLogin(@Valid @RequestBody StudentLoginRequest request) {
        LoginResponse response = authService.studentLogin(request);
        return ResponseEntity.ok(ApiResponse.success("Đăng nhập thành công", response));
    }

    @Operation(summary = "Đăng nhập cổng phản hồi của người liên hệ bằng số điện thoại")
    @PostMapping("/contact/login")
    public ResponseEntity<ApiResponse<LoginResponse>> contactLogin(@Valid @RequestBody ContactLoginRequest request) {
        LoginResponse response = authService.contactLogin(request);
        return ResponseEntity.ok(ApiResponse.success("Đăng nhập thành công", response));
    }

    @Operation(summary = "Đăng ký tài khoản người liên hệ bằng lời mời của sinh viên",
            description = "Chỉ đăng ký được khi số điện thoại có lời mời còn hạn và mã OTP khớp mã sinh viên vừa tạo. "
                    + "Nếu số đã có tài khoản, đăng nhập rồi gọi /api/v1/contacts/me/invitations/accept.")
    @PostMapping("/contact/register")
    public ResponseEntity<ApiResponse<LoginResponse>> registerContact(@Valid @RequestBody ContactRegisterRequest request) {
        LoginResponse response = authService.registerContact(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.<LoginResponse>builder()
                .code(HttpStatus.CREATED.value())
                .message("Đăng ký tài khoản thành công")
                .data(response)
                .build());
    }

    @Operation(summary = "Cấp lại access token bằng refresh token (refresh token cũ bị thu hồi)")
    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<LoginResponse>> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        LoginResponse response = authService.refresh(request);
        return ResponseEntity.ok(ApiResponse.success("Làm mới phiên đăng nhập thành công", response));
    }

    @Operation(summary = "Đăng xuất: thu hồi refresh token (và gỡ FCM token của thiết bị nếu gửi kèm)")
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(@Valid @RequestBody RefreshTokenRequest request) {
        authService.logout(request);
        return ResponseEntity.ok(ApiResponse.success("Đăng xuất thành công", null));
    }

    @Operation(summary = "Thông tin tài khoản đang đăng nhập")
    @GetMapping("/me")
    public ResponseEntity<ApiResponse<MeResponse>> me(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(ApiResponse.success(authService.getCurrentUser(user)));
    }

    @Operation(summary = "Đổi mật khẩu (đăng xuất khỏi mọi thiết bị khác)")
    @PutMapping("/me/password")
    public ResponseEntity<ApiResponse<Void>> changePassword(@AuthenticationPrincipal User user,
                                                            @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(user, request);
        return ResponseEntity.ok(ApiResponse.success("Đổi mật khẩu thành công, vui lòng đăng nhập lại trên các thiết bị khác", null));
    }
}

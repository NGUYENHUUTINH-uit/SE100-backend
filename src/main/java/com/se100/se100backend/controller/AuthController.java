package com.se100.se100backend.controller;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.dto.LoginRequest;
import com.se100.se100backend.dto.LoginResponse;
import com.se100.se100backend.dto.RegisterRequest;
import com.se100.se100backend.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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

    @Operation(summary = "Đăng ký tài khoản sinh viên (Đối soát danh sách trường UIT, băm mật khẩu BCrypt)")
    @PostMapping("/register")
    public ResponseEntity<ApiResponse<String>> register(@Valid @RequestBody RegisterRequest request) {
        authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Đăng ký tài khoản sinh viên thành công!", null));
    }

    @Operation(summary = "Đăng nhập hệ thống (Sinh viên, Chuyên viên, Người liên hệ, Quản trị viên)")
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<LoginResponse>> login(@Valid @RequestBody LoginRequest request) {
        LoginResponse response = authService.login(request);
        return ResponseEntity.ok(ApiResponse.success("Đăng nhập thành công", response));
    }
}

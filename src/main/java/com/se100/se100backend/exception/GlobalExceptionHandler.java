package com.se100.se100backend.exception;

import com.se100.se100backend.dto.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

@ControllerAdvice
public class GlobalExceptionHandler {

    // Bắt các lỗi chung (Exception)
    @ExceptionHandler(value = Exception.class)
    public ResponseEntity<ApiResponse<String>> handlingException(Exception exception) {
        ApiResponse<String> apiResponse = new ApiResponse<>();
        
        apiResponse.setCode(500); // Lỗi Server
        apiResponse.setMessage(exception.getMessage());
        
        return ResponseEntity.badRequest().body(apiResponse);
    }

    // Bắt các lỗi do mình tự định nghĩa (ví dụ: RuntimeException)
    @ExceptionHandler(value = RuntimeException.class)
    public ResponseEntity<ApiResponse<String>> handlingRuntimeException(RuntimeException exception) {
        ApiResponse<String> apiResponse = new ApiResponse<>();
        
        apiResponse.setCode(400); // Lỗi từ phía người dùng request
        apiResponse.setMessage(exception.getMessage());
        
        return ResponseEntity.badRequest().body(apiResponse);
    }
}
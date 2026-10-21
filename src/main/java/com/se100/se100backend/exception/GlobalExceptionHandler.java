package com.se100.se100backend.exception;

import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.security.JwtAccessDeniedHandler;
import com.se100.se100backend.service.SystemLogService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@RequiredArgsConstructor
@RestControllerAdvice(basePackages = "com.se100.se100backend")
public class GlobalExceptionHandler {

    private final SystemLogService systemLogService;

    // Bắt lỗi nghiệp vụ do hệ thống tự định nghĩa
    @ExceptionHandler(value = AppException.class)
    public ResponseEntity<ApiResponse<Object>> handlingAppException(AppException exception) {
        ErrorCode errorCode = exception.getErrorCode();

        ApiResponse<Object> apiResponse = ApiResponse.builder()
                .code(errorCode.getCode())
                .message(exception.getMessage())
                .build();

        return ResponseEntity.status(errorCode.getHttpStatus()).body(apiResponse);
    }

    // Bắt lỗi từ chối quyền truy cập (Spring Security)
    @ExceptionHandler(value = AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Object>> handlingAccessDeniedException(AccessDeniedException exception,
                                                                            HttpServletRequest request) {
        // NFR-03: lượt bị chặn bởi @PreAuthorize cũng phải ghi nhật ký
        JwtAccessDeniedHandler.logDenied(systemLogService, request.getMethod() + " " + request.getRequestURI());
        ErrorCode errorCode = ErrorCode.UNAUTHORIZED;

        ApiResponse<Object> apiResponse = ApiResponse.builder()
                .code(errorCode.getCode())
                .message(errorCode.getMessage())
                .build();

        return ResponseEntity.status(errorCode.getHttpStatus()).body(apiResponse);
    }

    // Bắt lỗi Validation dữ liệu đầu vào (@Valid @NotNull @Size...)
    @ExceptionHandler(value = MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Map<String, String>>> handlingValidation(MethodArgumentNotValidException exception) {
        Map<String, String> errors = new HashMap<>();
        exception.getBindingResult().getAllErrors().forEach(error -> {
            String fieldName = ((FieldError) error).getField();
            String errorMessage = error.getDefaultMessage();
            errors.put(fieldName, errorMessage);
        });

        ApiResponse<Map<String, String>> apiResponse = ApiResponse.<Map<String, String>>builder()
                .code(ErrorCode.INVALID_REQUEST.getCode())
                .message("Dữ liệu đầu vào không hợp lệ")
                .data(errors)
                .build();

        return ResponseEntity.status(ErrorCode.INVALID_REQUEST.getHttpStatus()).body(apiResponse);
    }

    // Tham số query / path sai kiểu, ví dụ ?role=FOO hoặc /users/abc
    @ExceptionHandler(value = MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Object>> handlingTypeMismatch(MethodArgumentTypeMismatchException exception) {
        String message = "Giá trị không hợp lệ cho tham số '" + exception.getName() + "'";
        Class<?> requiredType = exception.getRequiredType();
        if (requiredType != null && requiredType.isEnum()) {
            message += ". Cho phép: " + Arrays.toString(requiredType.getEnumConstants());
        }
        return badRequest(message);
    }

    // Body JSON sai cú pháp hoặc giá trị enum không tồn tại
    @ExceptionHandler(value = HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Object>> handlingNotReadable(HttpMessageNotReadableException exception) {
        return badRequest("Dữ liệu gửi lên không đúng định dạng JSON hoặc chứa giá trị không hợp lệ");
    }

    // Vi phạm ràng buộc DB (unique, khóa ngoại) do hai thao tác chạy đồng thời
    @ExceptionHandler(value = DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Object>> handlingDataIntegrity(DataIntegrityViolationException exception) {
        log.warn("Vi phạm ràng buộc dữ liệu: {}", exception.getMostSpecificCause().getMessage());
        ErrorCode errorCode = ErrorCode.DATA_CONFLICT;
        ApiResponse<Object> apiResponse = ApiResponse.builder()
                .code(errorCode.getCode())
                .message(errorCode.getMessage())
                .build();
        return ResponseEntity.status(errorCode.getHttpStatus()).body(apiResponse);
    }

    private ResponseEntity<ApiResponse<Object>> badRequest(String message) {
        ApiResponse<Object> apiResponse = ApiResponse.builder()
                .code(ErrorCode.INVALID_REQUEST.getCode())
                .message(message)
                .build();
        return ResponseEntity.status(ErrorCode.INVALID_REQUEST.getHttpStatus()).body(apiResponse);
    }

    // Bắt các ngoại lệ chưa được phân loại (Server Error)
    @ExceptionHandler(value = Exception.class)
    public ResponseEntity<ApiResponse<Object>> handlingException(Exception exception) {
        log.error("Unhandled Exception: ", exception);

        ApiResponse<Object> apiResponse = ApiResponse.builder()
                .code(ErrorCode.UNCATEGORIZED_EXCEPTION.getCode())
                .message(ErrorCode.UNCATEGORIZED_EXCEPTION.getMessage())
                .build();

        return ResponseEntity.status(ErrorCode.UNCATEGORIZED_EXCEPTION.getHttpStatus()).body(apiResponse);
    }
}
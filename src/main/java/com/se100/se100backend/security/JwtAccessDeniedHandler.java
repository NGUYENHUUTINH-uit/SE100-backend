package com.se100.se100backend.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.se100.se100backend.dto.ApiResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.service.SystemLogService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Đã đăng nhập nhưng sai quyền: trả 403 cùng định dạng ApiResponse và ghi DENIED vào System_Logs (NFR-03).
 */
@Component
@RequiredArgsConstructor
public class JwtAccessDeniedHandler implements AccessDeniedHandler {

    static final String ACTION_ACCESS_DENIED = "ACCESS_DENIED";
    private static final int MAX_NOTE_LENGTH = 500;

    private final SystemLogService systemLogService;

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException exception)
            throws IOException {
        logDenied(systemLogService, request.getMethod() + " " + request.getRequestURI());

        ErrorCode errorCode = ErrorCode.UNAUTHORIZED;
        response.setStatus(errorCode.getHttpStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");

        ApiResponse<Object> apiResponse = ApiResponse.builder()
                .code(errorCode.getCode())
                .message(errorCode.getMessage())
                .build();
        response.getWriter().write(new ObjectMapper().writeValueAsString(apiResponse));
        response.flushBuffer();
    }

    /**
     * Dùng chung với GlobalExceptionHandler cho trường hợp bị chặn ở @PreAuthorize.
     * Đường dẫn ghi vào Note: DB bắt TargetEntity và TargetEntityID cùng NULL hoặc cùng có giá trị (ck_log_target).
     */
    public static void logDenied(SystemLogService systemLogService, String request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        User user = authentication != null && authentication.getPrincipal() instanceof User principal ? principal : null;
        String note = request.length() > MAX_NOTE_LENGTH ? request.substring(0, MAX_NOTE_LENGTH) : request;
        systemLogService.log(user, ACTION_ACCESS_DENIED, null, null, LogResult.DENIED, note);
    }
}

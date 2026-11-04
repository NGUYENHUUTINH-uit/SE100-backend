package com.se100.se100backend.service;

import com.se100.se100backend.dto.admin.*;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import org.springframework.data.domain.Pageable;

/**
 * Quản lý tài khoản - chỉ dành cho ADMIN. Mọi thao tác thay đổi đều ghi System_Logs kèm lý do.
 */
public interface AdminUserService {

    PageResponse<UserSummaryResponse> search(UserFilter filter, Pageable pageable);

    UserStatsResponse getStats();

    UserDetailResponse getDetail(User admin, Integer userId);

    TemporaryPasswordResponse createStaffAccount(User admin, CreateStaffAccountRequest request);

    UserDetailResponse updateStatus(User admin, Integer userId, UpdateAccountStatusRequest request);

    TemporaryPasswordResponse resetPassword(User admin, Integer userId, AccountActionRequest request);

    void softDelete(User admin, Integer userId, AccountActionRequest request);

    /** Mọi điều kiện đều tuỳ chọn; includeDeleted = false thì ẩn tài khoản đã xóa mềm */
    record UserFilter(UserRole role, UserStatus status, String keyword, boolean includeDeleted) {
    }
}

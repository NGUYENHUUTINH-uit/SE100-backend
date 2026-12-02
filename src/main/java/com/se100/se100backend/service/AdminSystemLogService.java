package com.se100.se100backend.service;

import com.se100.se100backend.dto.admin.PageResponse;
import com.se100.se100backend.dto.admin.SystemLogResponse;
import com.se100.se100backend.enums.LogResult;

import java.time.LocalDate;
import java.util.List;

public interface AdminSystemLogService {

    /**
     * Nhật ký mới nhất trước. username = "system" lọc các dòng do hệ thống ghi.
     * from/to là ngày theo giờ ứng dụng, to tính hết ngày đó.
     */
    PageResponse<SystemLogResponse> search(String username, String action, LogResult result,
                                           LocalDate from, LocalDate to, int page, int size);

    List<String> listActions();
}

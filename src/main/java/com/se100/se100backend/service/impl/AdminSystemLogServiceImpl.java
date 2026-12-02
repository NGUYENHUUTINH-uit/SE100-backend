package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.admin.PageResponse;
import com.se100.se100backend.dto.admin.SystemLogResponse;
import com.se100.se100backend.entity.SystemLog;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.SystemLogRepository;
import com.se100.se100backend.repository.specification.SystemLogSpecifications;
import com.se100.se100backend.service.AdminSystemLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AdminSystemLogServiceImpl implements AdminSystemLogService {

    static final String SYSTEM_KEYWORD = "system";
    static final int MAX_PAGE_SIZE = 100;

    private final SystemLogRepository systemLogRepository;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<SystemLogResponse> search(String username, String action, LogResult result,
                                                  LocalDate from, LocalDate to, int page, int size) {
        if (from != null && to != null && to.isBefore(from)) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Ngày kết thúc phải sau ngày bắt đầu");
        }
        List<Specification<SystemLog>> filters = new ArrayList<>();
        if (StringUtils.hasText(username)) {
            filters.add(SYSTEM_KEYWORD.equalsIgnoreCase(username.trim())
                    ? SystemLogSpecifications.bySystem()
                    : SystemLogSpecifications.usernameContains(username));
        }
        if (StringUtils.hasText(action)) filters.add(SystemLogSpecifications.hasAction(action.trim()));
        if (result != null) filters.add(SystemLogSpecifications.hasResult(result));
        if (from != null) filters.add(SystemLogSpecifications.createdFrom(from.atStartOfDay()));
        if (to != null) filters.add(SystemLogSpecifications.createdBefore(to.plusDays(1).atStartOfDay()));

        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "logId")));
        return PageResponse.of(systemLogRepository.findAll(Specification.allOf(filters), pageable),
                logs -> logs.stream().map(AdminSystemLogServiceImpl::toResponse).toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> listActions() {
        return systemLogRepository.findDistinctActions();
    }

    private static SystemLogResponse toResponse(SystemLog log) {
        User user = log.getUser();
        return SystemLogResponse.builder()
                .logId(log.getLogId())
                .createdAt(log.getCreatedAt())
                .userId(user == null ? null : user.getUserId())
                .username(user == null ? null : user.getUsername())
                .role(user == null ? null : user.getRole())
                .action(log.getAction())
                .targetEntity(log.getTargetEntity())
                .targetEntityId(log.getTargetEntityId())
                .result(log.getResult())
                .ipAddress(log.getIpAddress())
                .build();
    }
}

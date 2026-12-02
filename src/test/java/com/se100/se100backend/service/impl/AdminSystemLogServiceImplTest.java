package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.admin.PageResponse;
import com.se100.se100backend.dto.admin.SystemLogResponse;
import com.se100.se100backend.entity.SystemLog;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.SystemLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdminSystemLogServiceImplTest {

    private SystemLogRepository repository;
    private AdminSystemLogServiceImpl service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        repository = mock(SystemLogRepository.class);
        service = new AdminSystemLogServiceImpl(repository);
        SystemLog byAdmin = SystemLog.builder().logId(2).action("ADMIN_CHANGE_STATUS").targetEntity("User").targetEntityId(9)
                .result(LogResult.SUCCESS).note("lý do nhạy cảm")
                .user(User.builder().userId(1).username("admin").role(UserRole.ADMIN).build()).build();
        SystemLog bySystem = SystemLog.builder().logId(1).action("SYSTEM_SOS_BACKUP_NOTIFIED").result(LogResult.SUCCESS).build();
        when(repository.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<>(List.of(byAdmin, bySystem), inv.getArgument(1), 2));
    }

    private Pageable capturedPageable() {
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findAll(org.mockito.ArgumentMatchers.<Specification<SystemLog>>any(), captor.capture());
        return captor.getValue();
    }

    @Test
    void mapsUserAndSystemRows() {
        PageResponse<SystemLogResponse> res = service.search(null, null, null, null, null, 0, 50);

        assertThat(res.getTotalElements()).isEqualTo(2);
        SystemLogResponse admin = res.getContent().get(0);
        assertThat(admin.getUsername()).isEqualTo("admin");
        assertThat(admin.getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(admin.getTargetEntityId()).isEqualTo(9);
        SystemLogResponse system = res.getContent().get(1);
        assertThat(system.getUserId()).isNull();
        assertThat(system.getUsername()).isNull();
    }

    @Test
    void newestFirstAndPageSizeCapped() {
        service.search("cv", "LOGIN", LogResult.DENIED, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1), -3, 1000);

        Pageable p = capturedPageable();
        assertThat(p.getPageNumber()).isZero();
        assertThat(p.getPageSize()).isEqualTo(AdminSystemLogServiceImpl.MAX_PAGE_SIZE);
        assertThat(p.getSort().getOrderFor("createdAt").getDirection()).isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void toBeforeFromRejected() {
        assertThatThrownBy(() -> service.search(null, null, null, LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 1), 0, 50))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(ErrorCode.INVALID_REQUEST);
        verifyNoInteractions(repository);
    }
}

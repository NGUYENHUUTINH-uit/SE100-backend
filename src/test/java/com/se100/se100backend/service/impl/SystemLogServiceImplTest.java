package com.se100.se100backend.service.impl;

import com.se100.se100backend.entity.SystemLog;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.repository.SystemLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SystemLogServiceImplTest {

    private SystemLogRepository repository;
    private SystemLogServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(SystemLogRepository.class);
        PlatformTransactionManager tm = mock(PlatformTransactionManager.class);
        when(tm.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        service = new SystemLogServiceImpl(repository, tm);
    }

    private SystemLog saved() {
        ArgumentCaptor<SystemLog> captor = ArgumentCaptor.forClass(SystemLog.class);
        verify(repository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void halfTargetIsMovedToNoteToSatisfyCkLogTarget() {
        service.log(null, "X", "Users", null, LogResult.DENIED, "chi tiết");

        SystemLog log = saved();
        assertThat(log.getTargetEntity()).isNull();
        assertThat(log.getTargetEntityId()).isNull();
        assertThat(log.getNote()).isEqualTo("chi tiết | target=Users#null");
    }

    @Test
    void userLogKeepsBothTargetFields() {
        service.log(User.builder().userId(7).build(), "LOGIN", LogResult.SUCCESS);

        SystemLog log = saved();
        assertThat(log.getTargetEntity()).isEqualTo("Users");
        assertThat(log.getTargetEntityId()).isEqualTo(7);
    }

    @Test
    void repositoryFailureNeverBreaksCaller() {
        when(repository.save(any())).thenThrow(new RuntimeException("db down"));

        service.log(null, "LOGIN", LogResult.DENIED); // không ném lỗi
    }
}

package com.se100.se100backend.service.impl;

import com.se100.se100backend.entity.SystemLog;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.repository.SystemLogRepository;
import com.se100.se100backend.service.SystemLogService;
import com.se100.se100backend.util.ClientIpResolver;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
public class SystemLogServiceImpl implements SystemLogService {

    private final SystemLogRepository systemLogRepository;
    private final TransactionTemplate requiresNewTransaction;

    public SystemLogServiceImpl(SystemLogRepository systemLogRepository, PlatformTransactionManager transactionManager) {
        this.systemLogRepository = systemLogRepository;
        this.requiresNewTransaction = new TransactionTemplate(transactionManager);
        this.requiresNewTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public void log(User user, String action, LogResult result) {
        log(user, action, user != null ? "Users" : null, user != null ? user.getUserId() : null, result, null);
    }

    @Override
    public void log(User actor, String action, String targetEntity, Integer targetEntityId, LogResult result, String note) {
        if ((targetEntity == null) != (targetEntityId == null)) {
            // ck_log_target: thiếu một nửa thì bỏ cả cặp, giữ thông tin trong Note để không mất log
            note = (note == null ? "" : note + " | ") + "target=" + targetEntity + "#" + targetEntityId;
            targetEntity = null;
            targetEntityId = null;
        }
        String finalTargetEntity = targetEntity;
        Integer finalTargetEntityId = targetEntityId;
        String finalNote = note;
        try {
            requiresNewTransaction.executeWithoutResult(status -> systemLogRepository.save(SystemLog.builder()
                    .user(actor)
                    .action(action)
                    .targetEntity(finalTargetEntity)
                    .targetEntityId(finalTargetEntityId)
                    .result(result)
                    .ipAddress(ClientIpResolver.currentIp())
                    .note(finalNote)
                    .build()));
        } catch (Exception ex) {
            log.warn("Không ghi được System_Logs cho action {}: {}", action, ex.getMessage());
        }
    }
}

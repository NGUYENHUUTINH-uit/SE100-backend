package com.se100.se100backend.repository;

import com.se100.se100backend.entity.CallLog;
import com.se100.se100backend.enums.CallTarget;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CallLogRepository extends JpaRepository<CallLog, Integer> {

    boolean existsByRequestRequestIdAndTargetType(Integer requestId, CallTarget targetType);
}

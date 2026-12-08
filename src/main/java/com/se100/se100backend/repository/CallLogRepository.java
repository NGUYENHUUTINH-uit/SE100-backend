package com.se100.se100backend.repository;

import com.se100.se100backend.entity.CallLog;
import com.se100.se100backend.enums.CallTarget;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface CallLogRepository extends JpaRepository<CallLog, Integer> {

    boolean existsByRequestRequestIdAndTargetType(Integer requestId, CallTarget targetType);

    @Query("SELECT DISTINCT c.request.requestId FROM CallLog c WHERE c.request.requestId IN :requestIds AND c.targetType = :targetType")
    List<Integer> findRequestIdsWithTarget(@Param("requestIds") Collection<Integer> requestIds,
                                           @Param("targetType") CallTarget targetType);
}

package com.se100.se100backend.repository;

import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.SupportRequest;
import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface SupportRequestRepository extends JpaRepository<SupportRequest, Integer> {

    List<SupportRequest> findAllByStudentOrderByCreatedAtDesc(Student student);

    boolean existsByRequestCode(String requestCode);

    Optional<SupportRequest> findByRequestCode(String requestCode);

    Optional<SupportRequest> findByStudentAndIdempotencyKey(Student student, String idempotencyKey);

    Optional<SupportRequest> findTopByStudentAndSourceAndStatusInOrderByCreatedAtDesc(
            Student student,
            RequestSource source,
            Collection<RequestStatus> statuses
    );

    Optional<SupportRequest> findTopByStudentAndSourceAndCreatedAtAfterOrderByCreatedAtDesc(
            Student student,
            RequestSource source,
            LocalDateTime createdAt
    );
}
